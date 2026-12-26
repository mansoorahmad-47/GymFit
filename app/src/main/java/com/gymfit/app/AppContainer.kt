package com.gymfit.app

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.gymfit.app.ai.AiClient
import com.gymfit.app.ai.AiCoach
import com.gymfit.app.ai.OpenRouterApi
import com.gymfit.app.ai.OpenRouterConnection
import com.gymfit.app.anim.AnimationRepository
import com.gymfit.app.bodymap.BodyMapRepository
import com.gymfit.app.data.account.DriveAccount
import com.gymfit.app.data.catalog.ExerciseCatalog
import com.gymfit.app.data.chat.ChatRepository
import com.gymfit.app.data.food.FoodRepository
import com.gymfit.app.data.food.StepCounter
import com.gymfit.app.data.log.WorkoutLogRepository
import com.gymfit.app.data.plans.PlanRepository
import com.gymfit.app.data.settings.SettingsRepository
import com.gymfit.app.ui.components.ClipRepository
import com.gymfit.app.update.AppUpdater
import com.gymfit.app.update.FlavorModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** App-wide singletons (manual dependency injection). */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val catalog = ExerciseCatalog(context)
    val animations = AnimationRepository(context)
    val clips = ClipRepository(context)
    val bodyMap = BodyMapRepository(context)
    val settings = SettingsRepository(context)
    val plans = PlanRepository(context, catalog)
    val chats = ChatRepository(context)
    val log = WorkoutLogRepository(context)
    val food = FoodRepository(context)
    val steps = StepCounter(context)
    val drive = DriveAccount(context, http, plans, log, food, steps, chats)
    val openRouter = OpenRouterConnection(OpenRouterApi(http), settings, appScope)
    val aiClient = AiClient(http, openRouter::refreshQuota)
    val coach = AiCoach(aiClient, settings, catalog)
    val updater: AppUpdater = FlavorModule.createUpdater(context, settings, http, appScope)
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }
