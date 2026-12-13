package io.github.domenicogaudioso.mychat.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val KeyboardBackground = Color(0xFF0A2029)
private val KeyboardKey = Color(0xFF163B47)
private val KeyboardText = Color(0xFFF0FDFA)

fun removeLastCharacter(value: String): String =
    if (value.length >= 2 && value[value.lastIndex - 1].isHighSurrogate() && value.last().isLowSurrogate()) {
        value.dropLast(2)
    } else {
        value.dropLast(1)
    }

@Composable
fun InAppKeyboard(
    onText: (String) -> Unit,
    onBackspace: () -> Unit,
    onPaste: () -> Unit,
    onDone: () -> Unit,
) {
    var shift by remember { mutableStateOf(false) }
    var symbols by remember { mutableStateOf(false) }
    val letterRows = if (shift) {
        listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
    } else {
        listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    }
    val digitRows = listOf("1234567890", "@#€%&*-+()", "/.,;:!?'\"")

    Surface(color = KeyboardBackground, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            (if (symbols) digitRows else letterRows).forEachIndexed { index, row ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (index == 2 && !symbols) {
                        Key("⇧", selected = shift, onClick = { shift = !shift })
                    }
                    row.forEach { char ->
                        Key(char.toString(), onClick = {
                            onText(char.toString())
                            if (shift) shift = false
                        })
                    }
                    if (index == 2 && symbols) Key("⌫", onClick = onBackspace)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(40.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Key(if (symbols) "ABC" else "?123", onClick = { symbols = !symbols })
                Key("⌫", onClick = onBackspace)
                Key("spazio", modifier = Modifier.weight(2f), onClick = { onText(" ") })
                Key("Incolla", modifier = Modifier.weight(1.4f), onClick = onPaste)
                Key("↵", onClick = { onText("\n") })
                Key("✓", selected = true, onClick = onDone)
            }
        }
    }
}

@Composable
private fun RowScope.Key(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier.weight(1f),
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) Color(0xFF2DD4BF) else KeyboardKey,
        contentColor = if (selected) Color(0xFF07161E) else KeyboardText,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .height(40.dp)
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().height(40.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = if (label.length > 2) 12.sp else 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}