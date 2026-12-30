package com.quietbit.purefiles.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.quietbit.purefiles.R
import com.quietbit.purefiles.domain.model.BatchRenameTemplate
import com.quietbit.purefiles.domain.model.FileItem
import com.quietbit.purefiles.domain.util.BatchRenameEngine

@Composable
fun BatchRenameDialog(
    selectedItems: List<FileItem>,
    onConfirm: (BatchRenameTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    var prefix by remember { mutableStateOf("") }
    var suffix by remember { mutableStateOf("") }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var addNumbering by remember { mutableStateOf(true) }
    var startIndexText by remember { mutableStateOf("1") }

    val template = BatchRenameTemplate(
        prefix = prefix,
        suffix = suffix,
        findText = findText,
        replaceText = replaceText,
        addNumbering = addNumbering,
        startNumber = startIndexText.toIntOrNull() ?: 1,
        padWidth = 2
    )
    val previewPairs = remember(selectedItems, template) {
        BatchRenameEngine.previewRenames(selectedItems.take(3), template)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tools_batch_rename_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it },
                    label = { Text(stringResource(R.string.batch_prefix_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = suffix,
                    onValueChange = { suffix = it },
                    label = { Text(stringResource(R.string.batch_suffix_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = findText,
                    onValueChange = { findText = it },
                    label = { Text(stringResource(R.string.batch_find_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = replaceText,
                    onValueChange = { replaceText = it },
                    label = { Text(stringResource(R.string.batch_replace_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = addNumbering,
                        onCheckedChange = { addNumbering = it }
                    )
                    Text(stringResource(R.string.batch_numbering_toggle))
                }
                if (addNumbering) {
                    OutlinedTextField(
                        value = startIndexText,
                        onValueChange = { startIndexText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(stringResource(R.string.batch_start_index_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (previewPairs.isNotEmpty()) {
                    val sample = previewPairs.joinToString(", ") { "${it.first.name} → ${it.second}" }
                    Text(
                        text = stringResource(R.string.batch_preview_label, sample),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(template) }) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
