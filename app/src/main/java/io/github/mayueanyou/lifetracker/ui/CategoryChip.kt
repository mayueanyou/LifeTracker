package io.github.mayueanyou.lifetracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.mayueanyou.lifetracker.money.Category

/** A purchase's category, as a small pill; a tap offers the five, and the choice sticks for that shop. */
@Composable
fun CategoryChip(current: Category?, onPick: (Category) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val c = current ?: Category.OTHER
    Box {
        Surface(shape = RoundedCornerShape(10.dp), color = c.color().copy(alpha = .18f),
            modifier = Modifier.clickable { open = true }) {
            Text("${c.icon} ${c.label} ▾", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Category.entries.forEach { option ->
                DropdownMenuItem(text = { Text("${option.icon}  ${option.label}") }, onClick = { open = false; onPick(option) })
            }
        }
    }
}

/** A category's colour, stepped for the light or the dark theme. */
@Composable
fun Category.color(): Color = Color(if (androidx.compose.foundation.isSystemInDarkTheme()) dark else light)
