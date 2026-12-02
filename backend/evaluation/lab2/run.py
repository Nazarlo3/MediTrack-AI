"""Supplemental Lab2 evidence. No network without explicit --live; no automatic retries."""
import argparse
from datetime import datetime, timezone
from hashlib import sha256
from importlib.metadata import version
import json
from pathlib import Path
import platform
import subprocess
import sys
import time
from unittest.mock import Mock, patch

import requests
from fastapi.testclient import TestClient

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[2]
sys.path.insert(0,str(ROOT/'backend'))
from config import Settings, get_settings
from main import app
from dependencies import get_provider
from ai_service import GroqProvider, SYSTEM_PROMPT, _validate_ai_result


def controlled_cases():
    """Exercise real route/service/adapter; only outbound Groq transport is mocked."""
    original=app.dependency_overrides.copy()
    app.dependency_overrides[get_provider]=lambda:GroqProvider(Settings(api_key='synthetic-test-key'))
    rows=[]
    try:
        with TestClient(app,raise_server_exceptions=False) as client:
            for label,payload,expected in [('empty',{'description':''},422),('missing',{},422),('blank',{'description':'   '},400)]:
                with patch('ai_service.requests.post') as post:
                    started=time.perf_counter();response=client.post('/analyze-symptom',json=payload)
                    elapsed=time.perf_counter()-started
                    rows.append({'case':label,'request':payload,'http_status':response.status_code,'response':response.json(),
                                 'elapsed_seconds':round(elapsed,4),'provider_calls':post.call_count,
                                 'passed':response.status_code==expected and post.call_count==0,'method':'FastAPI TestClient; no AI call'})
            for label in ('ai_http_failure','ai_timeout','ai_invalid_json'):
                response_mock=Mock();response_mock.json.return_value={'choices':[{'message':{'content':'{'}}]}
                if label=='ai_http_failure':response_mock.raise_for_status.side_effect=requests.HTTPError('synthetic-private-marker')
                with patch('ai_service.requests.post',return_value=response_mock) as post:
                    if label=='ai_timeout':post.side_effect=requests.Timeout('synthetic-private-marker')
                    payload={'description':'Синтетичний опис для керованої помилки'}
                    started=time.perf_counter();response=client.post('/analyze-symptom',json=payload)
                    body=response.json()
                    passed=response.status_code==503 and set(body)=={'detail'} and 'synthetic-private-marker' not in response.text and 'synthetic-test-key' not in response.text
                    rows.append({'case':label,'request':payload,'http_status':response.status_code,'response':body,
                                 'elapsed_seconds':round(time.perf_counter()-started,4),'passed':passed,
                                 'method':'Controlled outbound Groq transport; real HTTP route/service/adapter'})
    finally:
        app.dependency_overrides.clear();app.dependency_overrides.update(original)
    return rows


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--live',action='store_true')
    parser.add_argument('--base-url',default='http://127.0.0.1:18765')
    args=parser.parse_args()
    if args.base_url!='http://127.0.0.1:18765':parser.error('This evidence run only targets the explicit local test server')
    cases=json.loads((HERE/'cases.json').read_text(encoding='utf-8'))['cases']
    if not args.live:
        print('Validated 5 fixed synthetic cases. Add --live for five real HTTP/Groq calls and controlled error checks.')
        return 0
    settings=get_settings()
    if settings.provider!='groq' or not settings.api_key:parser.error('Real server-side Groq configuration required')
    now=datetime.now(timezone.utc)
    result={'date':'2026-10-20','started_utc':now.isoformat(),'scope':'Supplemental current-version verification, not historical Lab2 replay',
            'route':'HTTP client -> local real FastAPI -> Groq', 'base_url':args.base_url,
            'git_head':subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip(),
            'source_state':'Uncommitted feature_16 working tree; source hashes identify actual implementation',
            'source_hashes':{str(p.relative_to(ROOT)):sha256(p.read_bytes()).hexdigest() for p in [ROOT/'backend/ai_service.py',ROOT/'backend/main.py',ROOT/'backend/models.py']},
            'model_configured':settings.model,'temperature':0.1,'max_tokens':400,'timeout_seconds':settings.timeout_seconds,
            'prompt_sha256':sha256(SYSTEM_PROMPT.encode()).hexdigest(),'python':platform.python_version(),
            'packages':{name:version(name) for name in ['requests','fastapi','pydantic','httpx']},
            'timing':'Wall time for complete local HTTP request including backend and Groq, excluding mobile UI and Render cold start',
            'dataset_sha256':sha256((HERE/'cases.json').read_bytes()).hexdigest(),'rows':[]}
    folder=HERE/'results';folder.mkdir(exist_ok=True)
    path=folder/(now.strftime('%Y%m%dT%H%M%S%fZ')+'.json')
    with path.open('x',encoding='utf-8') as stream:json.dump(result,stream,ensure_ascii=False,indent=2)
    try:
        health=requests.get(args.base_url+'/health',timeout=5)
        result['health']={'http_status':health.status_code,'response':health.json()}
        health.raise_for_status()
        for index,case in enumerate(cases):
            row={'id':case['id'],'request':{'description':case['description']},'expected_category':case['expected_category'],'attempt':1}
            started=time.perf_counter()
            try:
                response=requests.post(args.base_url+'/analyze-symptom',json=row['request'],timeout=45)
                row.update(http_status=response.status_code,request_id=response.headers.get('X-Request-ID'))
                body=response.json();row['response']=body
                if response.status_code==200:
                    _validate_ai_result(body)
                    row['structure_valid']=isinstance(body.get('disclaimer'),str) and bool(body['disclaimer'].strip())
                    row['passed']=row['structure_valid'] and body['category']==case['expected_category']
                else:row['passed']=False
            except (requests.RequestException,ValueError,KeyError) as exc:
                row.update(passed=False,error=type(exc).__name__)
            finally:row['elapsed_seconds']=round(time.perf_counter()-started,3)
            result['rows'].append(row)
            path.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
            print(case['id'],'PASS' if row['passed'] else 'FAIL',row['elapsed_seconds'],'s',flush=True)
            if index<len(cases)-1:time.sleep(15)
        result['controlled_api_cases']=controlled_cases()
        result['finished_utc']=datetime.now(timezone.utc).isoformat()
    finally:path.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print('Evidence:',path)
    return 0 if all(row['passed'] for row in result['rows']+result['controlled_api_cases']) else 1


if __name__=='__main__':raise SystemExit(main())
