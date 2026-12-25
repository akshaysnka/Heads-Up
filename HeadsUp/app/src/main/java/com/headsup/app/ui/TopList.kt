package com.headsup.app.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow

/**
 * A list that stays at the top when rows are added above, unless the user has scrolled away.
 * Without this, newly overdue work would load out of sight.
 */
@Composable
fun rememberTopList(firstKey: Any?, top: Int): LazyListState {
    val list = rememberLazyListState()
    // [top] counts taps on the tab that is already open, each of which scrolls back up.
    val seen = remember { intArrayOf(top) }
    LaunchedEffect(top) { if (seen[0] != top) { seen[0] = top; list.animateScrollToItem(0) } }
    var atTop by rememberSaveable { mutableStateOf(true) }
    var shown by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.collect { moving ->
            if (!moving) atTop = atTop && shown.isEmpty() || list.firstVisibleItemIndex == 0
        }
    }
    val key = firstKey.toString()
    SideEffect {
        if (key != shown) {
            if (atTop) list.requestScrollToItem(0)
            shown = key
        }
    }
    return list
}
