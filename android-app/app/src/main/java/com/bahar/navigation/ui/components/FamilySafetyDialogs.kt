package com.bahar.navigation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bahar.navigation.location.FamilyContact
import com.bahar.navigation.location.FamilySafetyManager
import com.bahar.navigation.location.FamilySafetyProfile

@Composable
fun FamilySafetySettingsDialog(
    initialProfile: FamilySafetyProfile,
    onSaveProfile: (boatName: String, contacts: List<FamilyContact>) -> Unit,
    onDismiss: () -> Unit
) {
    var boatName by remember { mutableStateOf(initialProfile.boatOrFisherName) }
    val contactsList = remember {
        mutableStateListOf<FamilyContact>().apply {
            addAll(initialProfile.contacts)
        }
    }
    var newContactName by remember { mutableStateOf("") }
    var newContactPhone by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "إعدادات إشعار الأهل وأمان الرحلة",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "احفظ اسم القارب/الصياد وأرقام الأهل أو الزملاء الموثوقين لإرسال خط سيرك ورسالة (وصلت بسلام) بضغطة واحدة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = boatName,
                    onValueChange = { boatName = it },
                    label = { Text("اسم الصياد أو القارب") },
                    placeholder = { Text("مثال: قارب الفجر - أبو أحمد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()

                Text(
                    text = "أرقام الأهل / الزملاء الموثوقين (${contactsList.size}):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )

                if (contactsList.isEmpty()) {
                    Text(
                        text = "لم تتم إضافة أرقام بعد — أضف رقماً واحداً على الأقل بالأسفل.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    contactsList.forEachIndexed { index, contact ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.name.ifBlank { "جهة اتصال موثوقة #${index + 1}" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = contact.phone,
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { contactsList.removeAt(index) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "حذف الرقم",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = newContactName,
                    onValueChange = { newContactName = it },
                    label = { Text("الاسم (اختياري، مثل: أخي / المنزل)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newContactPhone,
                        onValueChange = { newContactPhone = it },
                        label = { Text("رقم الهاتف (مع رمز الدولة)") },
                        placeholder = { Text("96777xxxxxxx") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val trimmed = newContactPhone.trim()
                            if (trimmed.isNotBlank()) {
                                contactsList.add(
                                    FamilyContact(
                                        name = newContactName.trim(),
                                        phone = trimmed
                                    )
                                )
                                newContactName = ""
                                newContactPhone = ""
                            }
                        },
                        enabled = newContactPhone.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("إضافة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pendingPhone = newContactPhone.trim()
                    val finalContacts = if (pendingPhone.isNotBlank()) {
                        contactsList.toList() + FamilyContact(newContactName.trim(), pendingPhone)
                    } else {
                        contactsList.toList()
                    }
                    onSaveProfile(boatName, finalContacts)
                    onDismiss()
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 46.dp)
            ) {
                Text("حفظ الإعدادات ✓", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyMessageDispatchDialog(
    title: String,
    subtitle: String,
    messageText: String,
    profile: FamilySafetyProfile,
    onEditContacts: () -> Unit,
    onMarkSentOrDone: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val phones = profile.contacts.map { it.phone }.filter { it.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = messageText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                if (profile.contacts.isEmpty()) {
                    OutlinedButton(
                        onClick = onEditContacts,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("إضافة رقم الأهل الآن")
                    }
                } else if (profile.contacts.size > 1) {
                    Text(
                        text = "إرسال واتساب إلى جهة محددة:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        profile.contacts.forEach { c ->
                            OutlinedButton(
                                onClick = {
                                    FamilySafetyManager.sendViaWhatsApp(context, c.phone, messageText)
                                    onMarkSentOrDone()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(c.name.ifBlank { c.phone }, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        FamilySafetyManager.sendViaSms(context, phones, messageText)
                        onMarkSentOrDone()
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("إرسال SMS", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        FamilySafetyManager.sendViaWhatsApp(
                            context = context,
                            phone = phones.firstOrNull(),
                            message = messageText
                        )
                        onMarkSentOrDone()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("إرسال واتساب", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("لاحقاً")
            }
        }
    )
}
