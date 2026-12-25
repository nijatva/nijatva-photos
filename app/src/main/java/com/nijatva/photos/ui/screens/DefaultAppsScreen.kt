package com.nijatva.photos.ui.screens

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.nijatva.photos.R
import com.nijatva.photos.data.AppChoice
import com.nijatva.photos.data.DefaultApps
import com.nijatva.photos.data.DefaultRole

/**
 * Default apps — which app opens each kind of file, in the spirit of Android's own
 * "Default apps" list, but limited to media, capture and creation roles.
 *
 * Nothing here talks to a server: a choice is a package name in this app's preferences, and
 * every launch re-checks that the app is still installed before using it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DefaultAppsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf<DefaultRole?>(null) }
    var version by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.default_apps_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.default_apps_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                stringResource(R.string.default_apps_intro),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            DefaultRole.entries.groupBy { it.groupRes }.forEach { (group, roles) ->
                Text(
                    stringResource(group),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
                Card(Modifier.fillMaxWidth()) {
                    Column {
                        roles.forEachIndexed { index, role ->
                            if (index > 0) {
                                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            }
                            DefaultAppRow(
                                context = context,
                                role = role,
                                version = version,
                                onClick = { picking = role }
                            )
                        }
                    }
                }
            }
        }
    }

    val role = picking
    if (role != null) {
        RolePickerSheet(
            context = context,
            role = role,
            onPick = { pkg ->
                DefaultApps.set(context, role, pkg)
                version++
                picking = null
            },
            onDismiss = { picking = null }
        )
    }
}

@Composable
private fun DefaultAppRow(
    context: Context,
    role: DefaultRole,
    version: Int,
    onClick: () -> Unit
) {
    val label = remember(version, role) { DefaultApps.savedLabel(context, role) }
    val icon = remember(version, role) { DefaultApps.savedIcon(context, role) }
    val usable = remember(version, role) { DefaultApps.savedIsUsable(context, role) }

    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AppIconBadge(icon)
        Column(Modifier.weight(1f)) {
            Text(stringResource(role.titleRes), style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    label == null -> stringResource(role.emptyRes)
                    !usable -> "$label — not installed"
                    else -> label
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (label != null && !usable) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RolePickerSheet(
    context: Context,
    role: DefaultRole,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val choices = remember(role) { DefaultApps.installed(context, role) }
    val current = remember(role) { DefaultApps.saved(context, role) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(
                stringResource(role.titleRes),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 2.dp)
            )
            Text(
                stringResource(R.string.default_apps_pick),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)
            )

            if (choices.isEmpty()) {
                Text(
                    stringResource(R.string.default_apps_none_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
            }

            choices.forEach { choice ->
                PickerRow(
                    icon = choice.icon,
                    label = choice.label,
                    selected = choice.packageName == current,
                    onClick = { onPick(choice.packageName) }
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 16.dp))

            PickerRow(
                icon = null,
                label = stringResource(role.emptyRes),
                selected = current == null,
                onClick = { onPick(null) }
            )
        }
    }
}

@Composable
private fun PickerRow(
    icon: Drawable?,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        AppIconBadge(icon, size = 36.dp)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AppIconBadge(icon: Drawable?, size: Dp = 40.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = remember(icon) {
            runCatching { icon?.toBitmap(width = 96, height = 96) }.getOrNull()
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(size)
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_default_app),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size / 2)
            )
        }
    }
}
