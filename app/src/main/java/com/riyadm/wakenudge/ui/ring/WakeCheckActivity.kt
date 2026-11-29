package com.riyadm.wakenudge.ui.ring

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.core.LocaleHelper
import com.riyadm.wakenudge.domain.model.AppSettings
import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.domain.model.MissionType
import com.riyadm.wakenudge.domain.repository.SettingsRepository
import com.riyadm.wakenudge.engine.RingStarter
import com.riyadm.wakenudge.engine.WakeCheckController
import com.riyadm.wakenudge.engine.WakeProof
import com.riyadm.wakenudge.engine.audio.SoundPreviewer
import com.riyadm.wakenudge.engine.bulb.BulbPhase
import com.riyadm.wakenudge.engine.bulb.SmartBulbController
import com.riyadm.wakenudge.engine.notify.Actions
import com.riyadm.wakenudge.missions.MissionHost
import com.riyadm.wakenudge.ui.components.WavyCircularProgress
import com.riyadm.wakenudge.ui.theme.ClockType
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeNudgeTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Still awake?" prompt: countdown (default 100s) and button or proof challenge.
 * If the user exits or switches away without verifying awake while [AppSettings.wakeCheckFailOnExit] is active,
 * the verification counts as failed and immediately triggers a re-ring (within re-ring limits) while recording the event.
 */
@AndroidEntryPoint
class WakeCheckActivity : ComponentActivity() {
    @Inject lateinit var wakeChecks: WakeCheckController
    @Inject lateinit var settingsRepo: SettingsRepository
    @Inject lateinit var previewer: SoundPreviewer
    @Inject lateinit var smartBulb: SmartBulbController
    @Inject lateinit var ringStarter: RingStarter

    @Volatile private var latestSettings = AppSettings()
    @Volatile private var resolvedOrFinishing = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        prompt = promptOf(intent)
        resolvedOrFinishing = false
        setContent {
            val s by settingsRepo.settings.collectAsState(initial = AppSettings())
            latestSettings = s
            val current = prompt
            LaunchedEffect(current.alarmId, s.smartBulb.enabled) {
                if (s.smartBulb.enabled) {
                    smartBulb.triggerEvent(BulbPhase.DROWSY_ALERT, "", s.smartBulb)
                } else {
                    smartBulb.previewPhase(BulbPhase.DROWSY_ALERT, s.smartBulb)
                }
            }
            WakeNudgeTheme(
                themeMode = s.themeMode,
                dynamicColor = s.dynamicColor,
                expressiveTheme = s.expressiveTheme,
                haptics = s.haptics,
                reduceMotion = s.lowSpecLegacyMode,
            ) {
                // Keyed by the prompt: a second alarm's check arriving while this screen is open starts afresh.
                key(current) {
                    BackHandler(enabled = !resolvedOrFinishing) {
                        handlePrematureExit()
                    }
                    if (current.proof) {
                        LaunchedEffect(Unit) {
                            while (true) {
                                previewer.playBundled(PROMPT_TONE, toggle = false)
                                delay(PROMPT_REPEAT_MS)
                            }
                        }
                        val sums = s.noTimedMissions
                        ProofCheckScreen(
                            deadlineMillis = current.deadline,
                            sums = sums,
                            failOnExit = s.wakeCheckFailOnExit,
                            onProof = { finishAfter { wakeChecks.answer(current.alarmId, if (sums) WakeProof.SUMS else WakeProof.FOCUS_TAP) } },
                            onExpired = {
                                resolvedOrFinishing = true
                                finishAndRemoveTask()
                            },
                        )
                    } else {
                        WakeCheckScreen(
                            deadlineMillis = current.deadline,
                            failOnExit = s.wakeCheckFailOnExit,
                            onAwake = { finishAfter { wakeChecks.answer(current.alarmId) } },
                            onCancel = { finishAfter { wakeChecks.cancelByUser(current.alarmId) } },
                            onExpired = {
                                resolvedOrFinishing = true
                                finishAndRemoveTask()
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resolvedOrFinishing = false
        prompt = promptOf(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!resolvedOrFinishing && !isChangingConfigurations) {
            handlePrematureExit()
        }
    }

    private fun handlePrematureExit() {
        if (resolvedOrFinishing) return
        val failOnExit = latestSettings.wakeCheckFailOnExit
        if (!failOnExit) return
        resolvedOrFinishing = true
        val alarmId = prompt.alarmId
        lifecycleScope.launch {
            try {
                val reRing = wakeChecks.onExitUnverified(alarmId, failOnExit = true)
                Toast.makeText(this@WakeCheckActivity, getString(R.string.wake_check_failed_exited), Toast.LENGTH_LONG).show()
                if (reRing != null) ringStarter.start(reRing)
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (t: Throwable) {
                android.util.Log.w("WakeCheck", "could not handle premature exit", t)
            } finally {
                finishAndRemoveTask()
            }
        }
    }

    /** The answer is stored, then the screen closes, even if storing it fails (the check then simply runs its course). */
    private fun finishAfter(block: suspend () -> Unit) {
        resolvedOrFinishing = true
        lifecycleScope.launch {
            try {
                block()
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (t: Throwable) {
                android.util.Log.w("WakeCheck", "could not record the answer", t)
            } finally {
                finishAndRemoveTask()
            }
        }
    }

    override fun onDestroy() {
        previewer.stop()
        super.onDestroy()
    }

    private data class Prompt(val alarmId: Long, val deadline: Long, val proof: Boolean)

    private var prompt by mutableStateOf(Prompt(0, 0, false))

    private fun promptOf(intent: Intent) = Prompt(
        intent.getLongExtra(Actions.EXTRA_ID, 0),
        intent.getLongExtra(EXTRA_DEADLINE, System.currentTimeMillis() + 100_000),
        intent.getBooleanExtra(EXTRA_PROOF, false),
    )

    companion object {
        const val EXTRA_DEADLINE = "deadline"

        /** The alarm asks for proof: the screen shows Focus Tap instead of its button. The engine checks again on answering. */
        const val EXTRA_PROOF = "proof"
        private const val PROMPT_TONE = "beacon"
        private const val PROMPT_REPEAT_MS = 15_000L
    }
}

@Composable
private fun WakeCheckScreen(
    deadlineMillis: Long,
    failOnExit: Boolean,
    onAwake: () -> Unit,
    onCancel: () -> Unit,
    onExpired: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalWakeHaptics.current
    val total = remember { (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(1_000) }
    val remainingMs by produceState(total) {
        while (true) {
            value = (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0)
            if (value == 0L) break
            delay(200)
        }
    }
    LaunchedEffect(remainingMs) { if (remainingMs == 0L) onExpired() }
    // Scrolls and shrinks the countdown in landscape or with a large font, so "I'm awake" is always reachable.
    BoxWithConstraints(Modifier.fillMaxSize().background(scheme.tertiaryContainer).safeDrawingPadding()) {
        val short = maxHeight < 560.dp
        val ring = minOf(220.dp, maxHeight * 0.3f).coerceAtLeast(120.dp)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                stringResource(R.string.wake_check_screen_title),
                style = if (short) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium,
                color = scheme.onTertiaryContainer, textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.wake_check_screen_body),
                style = MaterialTheme.typography.bodyLarge, color = scheme.onTertiaryContainer,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp, bottom = if (short) 16.dp else 24.dp),
            )
            if (failOnExit) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.errorContainer.copy(alpha = 0.85f),
                    modifier = Modifier.padding(bottom = 16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.wake_check_exit_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Box(contentAlignment = Alignment.Center) {
                WavyCircularProgress(progress = (remainingMs.toFloat() / total).coerceIn(0f, 1f), size = ring, color = scheme.tertiary, trackColor = scheme.surface.copy(alpha = 0.4f))
                Text(
                    "${(remainingMs + 999) / 1000}", style = ClockType.Readout, color = scheme.onTertiaryContainer,
                )
            }
            Button(
                onClick = { haptics.confirm(); onAwake() },
                modifier = Modifier.padding(top = if (short) 16.dp else 32.dp).fillMaxWidth().heightIn(min = 80.dp),
            ) { Text(stringResource(R.string.action_im_awake), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
            TextButton(onClick = onCancel, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.action_cancel_check)) }
        }
    }
}

/**
 * The check that needs proof: its countdown, and one round of Focus Tap, which works with a screen reader too. With
 * [sums] ("I can't do timed or physical missions") it asks for three sums instead: nothing timed.
 */
@Composable
internal fun ProofCheckScreen(
    deadlineMillis: Long,
    sums: Boolean,
    failOnExit: Boolean = true,
    onProof: () -> Unit,
    onExpired: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val remainingMs by produceState((deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0)) {
        while (true) {
            value = (deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0)
            if (value == 0L) break
            delay(200)
        }
    }
    LaunchedEffect(remainingMs) { if (remainingMs == 0L) onExpired() }
    val round = remember(sums) {
        listOf(if (sums) MissionConfig(MissionType.MATH, Difficulty.MEDIUM, count = SUMS_FOR_PROOF) else MissionConfig(MissionType.FOCUS_TAP, Difficulty.MEDIUM, count = 1))
    }
    Column(Modifier.fillMaxSize().background(scheme.tertiaryContainer).safeDrawingPadding().padding(16.dp)) {
        Text(
            stringResource(R.string.wake_check_screen_title), style = MaterialTheme.typography.headlineMedium,
            color = scheme.onTertiaryContainer, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(if (sums) R.string.wake_check_proof_body_sums else R.string.wake_check_proof_body) + "  " + "${(remainingMs + 999) / 1000}s",
            style = MaterialTheme.typography.bodyLarge, color = scheme.onTertiaryContainer,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
        )
        if (failOnExit) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = scheme.errorContainer.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.wake_check_exit_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onErrorContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        MissionHost(round, Modifier.weight(1f).fillMaxWidth(), onComplete = onProof)
    }
}

/** Sums that stand in for a round of Focus Tap: a few, at the backup mission's level, so it proves being up, not cleverness. */
private const val SUMS_FOR_PROOF = 3
