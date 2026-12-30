package com.adam.xai_client.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.adam.xai_client.ui.haptics.rememberHapticClick

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsMenu(
    onOpenModels: () -> Unit,
    onOpenRoles: () -> Unit,
    onOpenCharacters: () -> Unit,
    onOpenCompactionPrompts: () -> Unit,
    onOpenPricing: () -> Unit,
    onOpenUsage: () -> Unit,
    onOpenBackups: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Scaffold(topBar = { TopAppBar(title = { Text("Настройки") }) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Surface(shape = RoundedCornerShape(20.dp)) {
                Column {
                    SettingsLink("Модели", Icons.Default.Memory, onOpenModels)
                    SettingsLink("Роли", Icons.Default.Psychology, onOpenRoles)
                    SettingsLink("Персонажи", Icons.Default.Groups, onOpenCharacters)
                    SettingsLink("Промпты сжатия", Icons.Default.Summarize, onOpenCompactionPrompts)
                    SettingsLink("Тарифы", Icons.Default.AttachMoney, onOpenPricing)
                    SettingsLink("Использование", Icons.Default.BarChart, onOpenUsage)
                    SettingsLink("Резервные копии", Icons.Default.Backup, onOpenBackups)
                    SettingsLink("Настройки приложения", Icons.Default.Settings, onOpenSettings)
                }
            }
        }
    }
}

@Composable
private fun SettingsLink(label: String, icon: ImageVector, onOpen: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = rememberHapticClick(onOpen)),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) }
    )
}
