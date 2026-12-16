package com.yg.aitthub.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/** Scrollable content draws behind the dock; its last item can still clear the entire overlay. */
val LocalStudioBottomInset = compositionLocalOf { 0.dp }
