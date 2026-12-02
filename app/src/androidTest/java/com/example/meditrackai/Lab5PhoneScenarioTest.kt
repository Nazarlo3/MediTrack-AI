package com.example.meditrackai

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.example.meditrackai.data.LocalDataStore
import com.example.meditrackai.data.symptoms.DefaultSymptomRepository
import com.example.meditrackai.data.symptoms.SharedPreferencesSymptomHistorySource
import com.example.meditrackai.data.symptoms.toDomain
import com.example.meditrackai.domain.symptoms.AnalyzeSymptomUseCase
import com.example.meditrackai.network.*
import com.example.meditrackai.ui.SymptomCheckScreen
import com.example.meditrackai.ui.SymptomUiState
import com.example.meditrackai.ui.SymptomViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Opt-in device evidence. Real API + isolated local data; no user's history is changed. */
class Lab5PhoneScenarioTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val target = instrumentation.targetContext
    private val prefix = "lab5_phone_" + UUID.randomUUID() + "_"
    private val preferenceNames = mutableSetOf<String>()
    private val application = object : Application() {
        init { attachBaseContext(target) }
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): android.content.SharedPreferences {
            synchronized(preferenceNames) { preferenceNames += prefix + name }
            return target.getSharedPreferences(prefix + name, mode)
        }
    }
    private val viewModels = ViewModelStore()
    private lateinit var api: ControlledApi
    private lateinit var vm: SymptomViewModel

    private fun scenario(label: String = "ЛР5", block: () -> Unit) {
        assumeTrue("Explicit opt-in required", InstrumentationRegistry.getArguments().getString("lab5Phone") == "true")
        val baseUrl = requireNotNull(InstrumentationRegistry.getArguments().getString("lab5BaseUrl"))
        require(baseUrl == "http://127.0.0.1:18765/") { "Only the local test backend is permitted" }
        val client = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS).build()
        api = ControlledApi(Retrofit.Builder().baseUrl(baseUrl).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(MediTrackApi::class.java))
        val store = LocalDataStore(application)
        val repository = DefaultSymptomRepository(api, SharedPreferencesSymptomHistorySource(store))
        try {
            instrumentation.runOnMainSync {
                vm = SymptomViewModel(com.example.meditrackai.di.createMedicationRepository(application, store), repository, AnalyzeSymptomUseCase(repository))
                viewModels.put("lab5", vm)
            }
            compose.setContent {
                MaterialTheme {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                        Text("$label • СИНТЕТИЧНИЙ ТЕСТ • локальний backend → Groq", style = MaterialTheme.typography.labelSmall)
                        Box(Modifier.weight(1f)) { SymptomCheckScreen(viewModel = vm) }
                    }
                }
            }
            compose.waitUntil(10000) { !vm.historyLoading.value }
            compose.onNodeWithText("Аналіз AI").performClick()
            block()
        } finally {
            if (::vm.isInitialized) instrumentation.runOnMainSync { viewModels.clear() }
            synchronized(preferenceNames) { preferenceNames.forEach { target.deleteSharedPreferences(it) } }
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    private fun send(description: String) {
        compose.onNodeWithText("Опис симптому").performScrollTo().performTextReplacement(description)
        compose.onNodeWithText("Перевірити").performScrollTo().performClick()
    }

    private fun waitForSuccess(expectedHistory: Int) {
        compose.waitUntil(60000) { vm.uiState.value !is SymptomUiState.Loading }
        assertTrue("Expected success; actual: " + vm.uiState.value, vm.uiState.value is SymptomUiState.Success)
        compose.waitUntil(10000) { vm.historyState.value.size == expectedHistory }
        assertNotNull("Updated backend must provide X-Request-ID", api.lastRequestId)
    }

    @Test fun liveAnalysisClarificationAndPersistentHistory() = scenario {
        send("Після прогулянки трохи втомився, інших скарг немає.")
        waitForSuccess(1)
        val initial = vm.uiState.value as SymptomUiState.Success
        compose.onAllNodesWithText(initial.result.explanation)[0].performScrollTo().assertIsDisplayed()
        save("01_mobile_success.png")
        compose.onNodeWithText("Ваше уточнення").performScrollTo()
            .performTextReplacement("Це почалося сьогодні, після відпочинку стає краще.")
        compose.onNodeWithText("Надіслати уточнення").performScrollTo().performClick()
        waitForSuccess(2)
        val clarified = vm.uiState.value as SymptomUiState.Success
        assertEquals(true, clarified.result.contextUsed)
        assertNotEquals(initial.analysisId, clarified.analysisId)
        val saved = runBlocking { LocalDataStore(application).load().first }
        assertEquals(2, saved.size)
        assertTrue(saved.first().description.contains("Уточнення 1:"))
        compose.onAllNodesWithText("Відкрити деталі")[0].performScrollTo().performClick()
        compose.onNodeWithText("Збережений результат").assertIsDisplayed()
        assertEquals(saved.first().id, vm.selectedHistory.value?.id)
        assertEquals(2, api.realCalls)
    }

    @Test fun controlledNetworkErrorAndRealRetry() = scenario {
        api.failNext = true
        val description = "Після звичайного навантаження відчуваю легку втому."
        send(description)
        compose.waitUntil(10000) { vm.uiState.value is SymptomUiState.Error }
        assertTrue(vm.historyState.value.isEmpty())
        compose.onNodeWithText("Спробувати ще раз").performScrollTo().assertIsDisplayed()
        save("02_mobile_error.png")
        compose.onNodeWithText("Спробувати ще раз").performClick()
        waitForSuccess(1)
        assertEquals(description, vm.historyState.value.single().description)
        compose.onNodeWithText("Опис симптому").performScrollTo().assertTextContains(description)
        assertEquals(1, api.realCalls)
    }

    @Test fun cancelInitialAndClarificationKeepsDraftsAndHistory() = scenario {
        api.gate = CompletableDeferred()
        val description = "Трохи втомився після довгої прогулянки."
        send(description)
        compose.onNodeWithText("Скасувати аналіз").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(SymptomUiState.Idle, vm.uiState.value) }
        compose.onNodeWithText("Опис симптому").performScrollTo().assertTextContains(description)
        assertTrue(vm.historyState.value.isEmpty())
        assertEquals(0, api.realCalls)
        api.gate = null
        compose.onNodeWithText("Перевірити").performScrollTo().performClick()
        waitForSuccess(1)
        val previous = vm.uiState.value
        val draft = "Стан поліпшився після відпочинку."
        api.gate = CompletableDeferred()
        compose.onNodeWithText("Ваше уточнення").performScrollTo().performTextReplacement(draft)
        compose.onNodeWithText("Надіслати уточнення").performScrollTo().performClick()
        compose.onNodeWithText("Скасувати аналіз").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(previous, vm.uiState.value) }
        compose.onNodeWithText("Ваше уточнення").performScrollTo().assertTextContains(draft)
        save("03_mobile_cancelled_clarification.png")
        assertEquals(1, vm.historyState.value.size)
        assertEquals(1, runBlocking { LocalDataStore(application).load().first.size })
        assertEquals(1, api.realCalls)
    }

    /** Reuses the isolated local-backend harness; run this method alone for Lab6. */
    @Test fun lab6InjuryClarificationChangesCategoryWithoutRewritingHistory() = scenario("ЛР6") {
        send("розбив монітор ногою")
        waitForSuccess(1)
        val initial = vm.uiState.value as SymptomUiState.Success
        assertEquals("травми та ушкодження", initial.result.category)
        assertEquals("увага", initial.result.urgency)
        assertFalse(initial.result.followUpQuestion.isNullOrBlank())
        compose.onAllNodesWithText(initial.result.explanation)[0].performScrollTo().assertIsDisplayed()
        save("04_lab6_initial.png")
        compose.onNodeWithText("Ваше уточнення").performScrollTo().performTextReplacement(
            "Ні, взагалі нічого не болить, не травмувався. Питаю лише про ремонт."
        )
        compose.onNodeWithText("Надіслати уточнення").performScrollTo().performClick()
        waitForSuccess(2)
        val clarified = vm.uiState.value as SymptomUiState.Success
        assertTrue(clarified.result.contextUsed == true)
        assertEquals("інше", clarified.result.category)
        assertEquals("звичайне", clarified.result.urgency)
        compose.onAllNodesWithText(clarified.result.explanation)[0].performScrollTo().assertIsDisplayed()
        save("05_lab6_clarified.png")
        val history = runBlocking { LocalDataStore(application).load().first }
        assertEquals(2, history.size)
        assertEquals(initial.result, history.last().response.toDomain())
        assertEquals(clarified.result, history.first().response.toDomain())
        assertTrue(history.first().description.contains("Уточнення 1:"))
        assertEquals(2, api.realCalls)
    }

    @Test fun lab6DurationAndIntensityReachAIAndHistory() = scenario("ЛР6 • тривалість та інтенсивність") {
        compose.onNodeWithText("Тривалість, днів").performScrollTo().performTextReplacement("31")
        compose.onNodeWithText("Перевірити").assertIsNotEnabled()
        compose.onNodeWithText("Тривалість, днів").performScrollTo().performTextReplacement("3")
        compose.onNodeWithText("Інтенсивність").performScrollTo().performTextReplacement("5")
        send("Вдарив гомілку об край ліжка, болить у місці удару. Рани немає.")
        waitForSuccess(1)
        val initial = vm.uiState.value as SymptomUiState.Success
        assertEquals("травми та ушкодження", initial.result.category)
        assertEquals(true, initial.result.detailsUsed)
        assertTrue(initial.result.explanation.contains("3 дн."))
        assertTrue(initial.result.explanation.contains("5/10"))
        compose.onAllNodesWithText(initial.result.explanation)[0].performScrollTo().assertIsDisplayed()
        save("06_lab6_details.png")
        compose.onNodeWithText("Ваше уточнення").performScrollTo().performTextReplacement("Після відпочинку стало легше.")
        compose.onNodeWithText("Надіслати уточнення").performScrollTo().performClick()
        waitForSuccess(2)
        val clarified = vm.uiState.value as SymptomUiState.Success
        assertEquals(true, clarified.result.contextUsed)
        assertEquals(true, clarified.result.detailsUsed)
        val history = runBlocking { LocalDataStore(application).load().first }
        assertEquals(2, history.size)
        assertEquals(initial.result, history.last().response.toDomain())
        assertTrue(history.first().description.contains("Тривалість: 3 дн.; Інтенсивність: 5/10"))
        compose.onAllNodesWithText("Відкрити деталі")[0].performScrollTo().performClick()
        compose.onNodeWithText("Збережений результат").assertIsDisplayed()
        save("07_lab6_details_history.png", historyDialog = true)
        assertEquals(2, api.realCalls)
    }

    @Test fun lab2SixRequiredScenariosOnCurrentVersion() = scenario("ЛР2 • додаткова перевірка 20.10.2026") {
        send("")
        compose.waitUntil(10000) { vm.uiState.value is SymptomUiState.Error }
        assertEquals(SymptomUiState.Error(com.example.meditrackai.domain.symptoms.SymptomError.INVALID_INPUT), vm.uiState.value)
        assertEquals(0, api.realCalls)

        api.failNext = true
        send("Після довгої прогулянки трохи втомився, інших скарг немає.")
        compose.waitUntil(10000) { vm.uiState.value is SymptomUiState.Error }
        assertEquals(SymptomUiState.Error(com.example.meditrackai.domain.symptoms.SymptomError.NETWORK), vm.uiState.value)
        compose.onNodeWithText("Спробувати ще раз").performScrollTo().assertIsDisplayed()
        assertTrue(vm.historyState.value.isEmpty())
        api.gate = CompletableDeferred()
        compose.onNodeWithText("Спробувати ще раз").performClick()
        compose.onNodeWithText("Скасувати аналіз").performScrollTo().assertIsDisplayed()
        assertEquals(SymptomUiState.Loading, vm.uiState.value)
        api.gate?.complete(Unit)
        api.gate = null
        waitForSuccess(1)
        val first = vm.uiState.value as SymptomUiState.Success
        assertEquals("загальне нездужання", first.result.category)
        compose.onAllNodesWithText(first.result.explanation)[0].performScrollTo().assertIsDisplayed()

        api.errorStatus = 503
        send("Синтетичний опис для помилки AI")
        compose.waitUntil(10000) { vm.uiState.value is SymptomUiState.Error }
        assertEquals(SymptomUiState.Error(com.example.meditrackai.domain.symptoms.SymptomError.SERVER), vm.uiState.value)
        compose.onNodeWithText("Спробувати ще раз").performScrollTo().assertIsDisplayed()
        assertEquals(1, vm.historyState.value.size)

        api.malformedNext = true
        send("Синтетичний опис для неправильного JSON")
        compose.waitUntil(10000) { vm.uiState.value is SymptomUiState.Error }
        val malformedError = vm.uiState.value as SymptomUiState.Error
        compose.onNodeWithText("Спробувати ще раз").performScrollTo().assertIsDisplayed()
        assertEquals(1, vm.historyState.value.size)

        send("Другий день кашляю, дихати можу нормально, травми не було.")
        waitForSuccess(2)
        val second = vm.uiState.value as SymptomUiState.Success
        assertEquals("респіраторне", second.result.category)
        assertNotEquals(first.analysisId, second.analysisId)
        compose.onAllNodesWithText(second.result.explanation)[0].performScrollTo().assertIsDisplayed()
        assertEquals(2, api.realCalls)
        val evidence = org.json.JSONObject().put("date", "2026-10-20").put("all_six_passed", true)
            .put("empty", "INVALID_INPUT; no API call")
            .put("backend_unavailable", "Controlled IOException; loading ended, retry shown")
            .put("success", first.result.category)
            .put("loading", "Observed while gated, then released to real FastAPI/Groq")
            .put("ai_error", "Controlled HTTP 503 at API boundary; SERVER and retry")
            .put("invalid_json", "Controlled malformed JSON parsed by Gson; " + malformedError.reason)
            .put("repeat", "New real result in same ViewModel/session: " + second.result.category)
            .put("real_groq_calls", api.realCalls).put("request_id", api.lastRequestId)
        File(target.cacheDir, "lab2-phone-scenario.json").writeText(evidence.toString(2))
    }

    private fun save(name: String, historyDialog: Boolean = false) {
        compose.waitForIdle()
        val root = if (historyDialog) compose.onNode(isRoot() and hasAnyDescendant(hasText("Збережений результат")))
            else compose.onRoot()
        val image = root.captureToImage().asAndroidBitmap()
        val directory = File(target.cacheDir, "lab5-phone")
        check(directory.isDirectory || directory.mkdirs())
        File(directory, name).outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private class ControlledApi(private val real: MediTrackApi) : MediTrackApi {
        @Volatile var failNext = false
        @Volatile var gate: CompletableDeferred<Unit>? = null
        @Volatile var realCalls = 0
        @Volatile var lastRequestId: String? = null
        @Volatile var errorStatus: Int? = null
        @Volatile var malformedNext = false
        override suspend fun analyzeSymptom(request: SymptomRequest): Response<SymptomResponse> {
            if (failNext) { failNext = false; throw IOException("Controlled lab5 network failure") }
            errorStatus?.let { code ->
                errorStatus = null
                return Response.error(code, "{\"detail\":\"AI-сервіс тимчасово недоступний\"}".toResponseBody())
            }
            if (malformedNext) {
                malformedNext = false
                return Response.success(com.google.gson.Gson().fromJson("{", SymptomResponse::class.java))
            }
            gate?.await()
            realCalls++
            return real.analyzeSymptom(request).also { lastRequestId = it.headers()["X-Request-ID"] }
        }
    }
}
