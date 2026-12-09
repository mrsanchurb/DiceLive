package com.dicelive.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dicelive.app.R
import com.dicelive.app.physics.DicePhysicsWorld
import com.dicelive.app.rendering.DiceSurfaceView
import com.dicelive.app.sensor.ShakeDetector
import com.dicelive.app.ui.components.DiceControls
import com.dicelive.app.ui.components.PowerChargeIndicator
import com.dicelive.app.ui.components.ResultBanner

/**
 * Full-screen edge-to-edge 3D dice screen with translucent floating controls and zero borders.
 */
@Composable
fun DiceScreen(
    viewModel: DiceViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val onRollCallback by rememberUpdatedState(newValue = { viewModel.rollDice() })
    val onResetCallback by rememberUpdatedState(newValue = viewModel::resetDice)
    val onSelectCountCallback by rememberUpdatedState(newValue = viewModel::selectDiceCount)
    val onChargeUpdateCallback by rememberUpdatedState(newValue = viewModel::onChargeUpdated)
    val onChargeReleaseCallback by rememberUpdatedState(newValue = viewModel::onChargeReleased)
    val onChargeCancelCallback by rememberUpdatedState(newValue = viewModel::onChargeCancelled)

    // Register accelerometer shake detector only while lifecycle is resumed
    val shakeDetector = remember(context) {
        ShakeDetector(
            context = context,
            onShake = { onRollCallback() }
        )
    }

    DisposableEffect(lifecycleOwner, shakeDetector) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> shakeDetector.start()
                Lifecycle.Event.ON_PAUSE -> shakeDetector.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            shakeDetector.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            shakeDetector.stop()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

        // Full-screen edge-to-edge 3D OpenGL canvas behind all system bars & floating overlays
        FullScreenDiceViewport(
            physicsWorld = viewModel.physicsWorld,
            onTapTray = onRollCallback,
            onDoubleTapTray = onResetCallback,
            onChargeUpdate = onChargeUpdateCallback,
            onChargeRelease = onChargeReleaseCallback,
            onChargeCancel = onChargeCancelCallback,
            modifier = Modifier.fillMaxSize()
        )

        if (isLandscape) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .widthIn(max = 300.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
            ) {
                ResultBanner(uiState = uiState)
                PowerChargeIndicator(chargeState = uiState.chargeState)
                DiceControls(
                    diceCount = uiState.diceCount,
                    onSelectDiceCount = onSelectCountCallback
                )
            }
        } else {
            // Top floating result banner
            ResultBanner(
                uiState = uiState,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )

            // Bottom floating power meter + 1 Die / 2 Dice selector
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                PowerChargeIndicator(chargeState = uiState.chargeState)
                DiceControls(
                    diceCount = uiState.diceCount,
                    onSelectDiceCount = onSelectCountCallback
                )
            }
        }
    }
}

@Composable
private fun FullScreenDiceViewport(
    physicsWorld: DicePhysicsWorld,
    onTapTray: () -> Unit,
    onDoubleTapTray: () -> Unit,
    onChargeUpdate: (Long) -> Unit,
    onChargeRelease: (Long) -> Unit,
    onChargeCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnTap by rememberUpdatedState(newValue = onTapTray)
    val latestOnDoubleTap by rememberUpdatedState(newValue = onDoubleTapTray)
    val latestOnChargeUpdate by rememberUpdatedState(newValue = onChargeUpdate)
    val latestOnChargeRelease by rememberUpdatedState(newValue = onChargeRelease)
    val latestOnChargeCancel by rememberUpdatedState(newValue = onChargeCancel)
    val viewportCd = stringResource(R.string.tray_viewport_cd)

    val surfaceView = remember(context, physicsWorld) {
        DiceSurfaceView(context = context, physicsWorld = physicsWorld).apply {
            contentDescription = viewportCd
        }
    }

    DisposableEffect(lifecycleOwner, surfaceView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> surfaceView.onResume()
                Lifecycle.Event.ON_PAUSE -> surfaceView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            surfaceView.onResume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            surfaceView.onPause()
        }
    }

    Box(
        modifier = modifier.semantics { contentDescription = viewportCd }
    ) {
        AndroidView(
            factory = { surfaceView },
            update = { view ->
                view.onTapTray = { latestOnTap() }
                view.onDoubleTapTray = { latestOnDoubleTap() }
                view.onChargeUpdate = { holdMs -> latestOnChargeUpdate(holdMs) }
                view.onChargeRelease = { holdMs -> latestOnChargeRelease(holdMs) }
                view.onChargeCancel = { latestOnChargeCancel() }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
