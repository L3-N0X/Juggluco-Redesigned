package tk.glucodata.ui.components

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tk.glucodata.R
import tk.glucodata.ui.data.GlucoseRepository
import tk.glucodata.ui.data.MealStore
import tk.glucodata.ui.model.GlucoseUnit
import tk.glucodata.ui.model.Ingredient
import tk.glucodata.ui.model.LogRecord
import tk.glucodata.ui.model.LogType
import tk.glucodata.ui.model.MealItem
import tk.glucodata.ui.model.NumberStore
import tk.glucodata.ui.model.toStoredLogValue
import tk.glucodata.ui.screens.ScreenLayout
import tk.glucodata.ui.theme.LocalLogbookColors
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DateFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.min

private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 24 * HOUR_MS

private data class Field(val type: LogType, val label: Int = -1)

private val CarbsField = Field(LogType.CARBS)
private val PrimaryFields = listOf(CarbsField, Field(LogType.RAPID_INSULIN))
private val OccasionalFields = listOf(Field(LogType.BASAL_INSULIN), Field(LogType.BLOOD_GLUCOSE))

private val SaveOrder = listOf(
    LogType.CARBS,
    LogType.RAPID_INSULIN,
    LogType.BASAL_INSULIN,
    LogType.BLOOD_GLUCOSE,
    LogType.CUSTOM
)

/**
 * Full-screen Material 3 Expressive logbook entry editor.
 *
 * Lives directly in the main activity window (never inside a secondary Dialog window) and uses
 * native Android decimal [OutlinedTextField] inputs so soft keyboard focus, IME resizing, and
 * decimal input stay 100% reliable on every Android device. Quick-value suggestions and recent
 * notes are learned from the user's own logbook off the main thread.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogEntryEditor(
    repository: GlucoseRepository,
    onDismiss: () -> Unit,
    entry: LogRecord? = null,
    onSaved: (String) -> Unit = {},
    onFeedbackWithUndo: ((message: String, undo: () -> Unit) -> Unit)? = null
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val unit by repository.unit.collectAsState()
    val logs by repository.logs.collectAsState()
    val labels by repository.labelConfig.collectAsState()
    val editing = entry != null
    val entryField = entry?.let {
        when (it.type) {
            LogType.CUSTOM -> Field(LogType.CUSTOM, it.nativeLabel ?: -1)
            LogType.MEAL -> CarbsField
            else -> Field(it.type)
        }
    }

    val fields = remember(entry?.id) {
        mutableStateListOf<Field>().apply { addAll(entryField?.let(::listOf) ?: PrimaryFields) }
    }
    val separator = remember { DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator }

    val amounts = remember(entry?.id) {
        mutableStateMapOf<Field, String>().apply {
            if (entry != null && entryField != null) {
                val shownVal = if (entryField.type == LogType.BLOOD_GLUCOSE) unit.toDisplay(entry.value) else entry.value
                put(entryField, plainAmount(shownVal, amountSpec(entryField.type, unit).decimals).replace('.', separator))
            }
        }
    }
    var activeField by remember(entry?.id) { mutableStateOf(entryField ?: CarbsField) }
    var pendingFocusField by remember(entry?.id) { mutableStateOf<Field?>(null) }
    var pendingHighDoseWarning by remember { mutableStateOf<String?>(null) }
    val focusRequesters = remember(entry?.id) { mutableMapOf<Field, FocusRequester>() }
    fun focusRequesterFor(field: Field): FocusRequester =
        focusRequesters.getOrPut(field) { FocusRequester() }
    val scrollState = rememberScrollState()

    var customTime by remember(entry?.id) { mutableStateOf(entry?.timestamp) }
    var note by remember(entry?.id) { mutableStateOf(entry?.note.orEmpty()) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(pendingFocusField, fields.size) {
        val target = pendingFocusField ?: return@LaunchedEffect
        if (target in fields) {
            kotlinx.coroutines.yield()
            try {
                focusRequesterFor(target).requestFocus()
            } catch (_: Throwable) {}
            if (target !in PrimaryFields) {
                try {
                    scrollState.animateScrollTo(scrollState.maxValue)
                } catch (_: Throwable) {}
            }
        }
        pendingFocusField = null
    }

    val mealsAvailable = MealStore.available && labels.editable &&
        (entry == null || (entryField == CarbsField && entry.nativeSource?.store == NumberStore.HERE))
    var mealItems by remember(entry?.id) { mutableStateOf<List<MealItem>>(emptyList()) }
    var mealChanged by remember(entry?.id) { mutableStateOf(false) }
    var catalog by remember { mutableStateOf<List<Ingredient>>(emptyList()) }
    var showMealComposer by remember { mutableStateOf(false) }

    LaunchedEffect(mealsAvailable, entry?.id) {
        if (!mealsAvailable) return@LaunchedEffect
        val (loadedCatalog, loadedItems) = withContext(Dispatchers.IO) {
            MealStore.ingredients() to (entry?.takeIf { it.mealPointer > 0 }?.let { MealStore.readMeal(it.mealPointer) }.orEmpty())
        }
        catalog = loadedCatalog
        if (!mealChanged) mealItems = loadedItems
    }
    val mealSummary = mealItems.mapNotNull { catalog.getOrNull(it.ingredient)?.name }.joinToString(", ")

    val history by produceState(LogHistory(), logs, unit) {
        value = withContext(Dispatchers.Default) { analyzeHistory(logs, unit, System.currentTimeMillis()) }
    }

    val glucoseUnitLabel = stringResource(unit.labelRes)
    val insulinUnitLabel = stringResource(R.string.unit_insulin_short)
    val carbsUnitLabel = stringResource(R.string.unit_carbs_short)
    val customFallback = stringResource(R.string.log_type_custom)
    val typeNames = LogType.entries.associateWith { stringResource(it.shortLabelRes) }

    fun unitLabel(field: Field): String = when {
        field.type == LogType.BLOOD_GLUCOSE -> glucoseUnitLabel
        field.type.unitLabelRes == R.string.unit_carbs_short -> carbsUnitLabel
        field.type.unitLabelRes == R.string.unit_insulin_short -> insulinUnitLabel
        else -> ""
    }

    fun fieldName(field: Field): String = if (field.type == LogType.CUSTOM) {
        labels.nameOf(field.label).ifBlank { entry?.labelName.orEmpty() }.ifBlank { customFallback }
    } else {
        labels.nameFor(field.type).ifBlank { typeNames.getValue(field.type) }
    }

    fun shown(text: String) = text.replace('.', separator)

    val parsed = fields.associateWith { field ->
        val raw = amounts[field].orEmpty().replace(',', '.')
        val spec = amountSpec(field.type, unit)
        val value = raw.toFloatOrNull()
        when {
            raw.isEmpty() -> AmountState.Empty
            raw.endsWith(".") && raw.dropLast(1).toFloatOrNull() != null -> AmountState.Incomplete
            value == null || value > spec.max || value < spec.min -> AmountState.Invalid
            else -> AmountState.Valid(value)
        }
    }

    val saveOrder = fields.sortedBy { field -> SaveOrder.indexOf(field.type) }
    val validParts = saveOrder.mapNotNull { field ->
        if (parsed[field] !is AmountState.Valid) return@mapNotNull null
        val normalized = amounts[field].orEmpty().replace(',', '.')
        val amount = shown(normalized)
        field to if (field.type == LogType.CUSTOM) {
            "${fieldName(field)} $amount"
        } else {
            formatAmount(field.type, amount, unitLabel(field))
        }
    }
    val canSave = validParts.isNotEmpty() &&
        parsed.values.none { it == AmountState.Invalid || it == AmountState.Incomplete }

    fun addField(field: Field, prefill: Float? = null) {
        if (field !in fields) fields.add(field)
        if (prefill != null) amounts[field] = shown(plainAmount(prefill, amountSpec(field.type, unit).decimals))
        activeField = field
        pendingFocusField = field
    }

    fun removeField(field: Field) {
        fields.remove(field)
        amounts.remove(field)
        focusRequesters.remove(field)
        if (activeField == field && fields.isNotEmpty()) {
            val next = fields.first()
            activeField = next
            pendingFocusField = next
        } else if (fields.isEmpty()) {
            focusManager.clearFocus()
        }
    }

    fun commitSave() {
        focusManager.clearFocus()
        if (entry != null && entryField != null) {
            val value = (parsed[entryField] as AmountState.Valid).value
            repository.updateLogEntry(
                entry,
                entry.type,
                toStoredLogValue(entryField.type, value, unit),
                timestamp = customTime ?: entry.timestamp,
                note = note.trim(),
                meal = mealItems.takeIf { mealChanged }
            )
        } else {
            val timestamp = customTime ?: System.currentTimeMillis()
            var pendingNote = note.trim()
            val savedRecords = mutableListOf<Pair<Field, Float>>()
            val saved = validParts.filter { (field, _) ->
                val value = (parsed[field] as AmountState.Valid).value
                val storedValue = toStoredLogValue(field.type, value, unit)
                repository.addLogEntry(
                    field.type,
                    storedValue,
                    pendingNote,
                    timestamp,
                    label = field.label,
                    meal = if (field == CarbsField) mealItems else emptyList()
                ).also { ok ->
                    if (ok) {
                        savedRecords.add(field to storedValue)
                        pendingNote = ""
                    }
                }
            }
            if (saved.isNotEmpty()) {
                val msg = context.getString(R.string.log_entry_saved, saved.joinToString(", ") { it.second })
                if (onFeedbackWithUndo != null) {
                    onFeedbackWithUndo(msg) {
                        val currentLogs = repository.logs.value
                        savedRecords.forEach { (field, storedValue) ->
                            val match = currentLogs.firstOrNull {
                                it.timestamp == timestamp && it.type == field.type && abs(it.value - storedValue) < 0.01f
                            }
                            if (match != null) repository.deleteLogEntry(match)
                        }
                    }
                } else {
                    onSaved(msg)
                }
            }
        }
        onDismiss()
    }

    fun save() {
        if (!canSave) return
        // Safety check for unusually high insulin doses (e.g. accidental extra digit)
        val implausible = validParts.firstOrNull { (field, _) ->
            val v = (parsed[field] as? AmountState.Valid)?.value ?: return@firstOrNull false
            when (field.type) {
                LogType.RAPID_INSULIN -> {
                    val typicalMax = history.quickValues[field]?.maxOrNull()
                    v > 40f || (typicalMax != null && v > maxOf(25f, typicalMax * 3f))
                }
                LogType.BASAL_INSULIN -> {
                    val typical = history.usualBasal ?: history.quickValues[field]?.maxOrNull()
                    v > 80f || (typical != null && v > maxOf(40f, typical * 2.5f))
                }
                else -> false
            }
        }
        if (implausible != null) {
            pendingHighDoseWarning = implausible.second
            return
        }
        commitSave()
    }

    val saveLabel = when {
        editing || validParts.isEmpty() -> stringResource(R.string.save)
        else -> stringResource(R.string.log_entry_save_summary, validParts.joinToString(", ") { it.second })
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(if (editing) R.string.log_entry_edit_title else R.string.log_entry_new_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        focusManager.clearFocus()
                        onDismiss()
                    }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.closename))
                    }
                },
                actions = {
                    if (editing && entry != null) {
                        IconButton(onClick = {
                            focusManager.clearFocus()
                            val deletedEntry = entry
                            repository.deleteLogEntry(deletedEntry)
                            val msg = context.getString(R.string.log_entry_deleted)
                            if (onFeedbackWithUndo != null) {
                                onFeedbackWithUndo(msg) {
                                    repository.addLogEntry(
                                        type = deletedEntry.type,
                                        value = deletedEntry.value,
                                        note = deletedEntry.note,
                                        timestamp = deletedEntry.timestamp,
                                        label = deletedEntry.nativeLabel ?: -1
                                    )
                                }
                            } else {
                                onSaved(msg)
                            }
                            onDismiss()
                        }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.delete),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    MessageBar()
                    Button(
                        onClick = ::save,
                        enabled = canSave,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ScreenLayout.Gutter, vertical = 12.dp)
                            .heightIn(min = 54.dp)
                    ) {
                        Text(
                            text = saveLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = ScreenLayout.Gutter, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Entry Date & Time Row
            EntryTimeRow(
                customTime = customTime,
                onPickDate = { showDatePicker = true },
                onPickTime = { showTimePicker = true },
                onReset = { customTime = null }.takeIf { !editing && customTime != null }
            )

            // 2. Expressive Native Numeric Input Cards
            // Carbs + Bolus sit side-by-side when creating a new entry (keeping Basal & BG above the keyboard)
            val showPrimarySideBySide = !editing && fields.size >= 2 &&
                fields[0] == PrimaryFields[0] && fields[1] == PrimaryFields[1]

            if (showPrimarySideBySide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrimaryFields.forEach { field ->
                        val spec = amountSpec(field.type, unit)
                        val withMeal = field == CarbsField && mealsAvailable
                        val isError = parsed[field] == AmountState.Invalid
                        val quickValues = history.quickValues[field].orEmpty()

                        AmountInputCard(
                            type = field.type,
                            label = fieldName(field),
                            valueText = amounts[field].orEmpty(),
                            unitText = unitLabel(field),
                            isFocused = field == activeField,
                            allowDecimals = spec.decimals > 0,
                            compact = true,
                            errorText = if (isError) {
                                stringResource(
                                    R.string.log_entry_out_of_range,
                                    shown(plainAmount(spec.min, spec.decimals)),
                                    shown(plainAmount(spec.max, spec.decimals))
                                )
                            } else null,
                            mealSummary = mealSummary.takeIf { withMeal && it.isNotEmpty() },
                            quickValues = quickValues,
                            formatQuick = { value ->
                                val amount = shown(plainAmount(value, spec.decimals))
                                if (field.type == LogType.CUSTOM) amount
                                else formatAmount(field.type, amount, unitLabel(field))
                            },
                            onValueChange = { input ->
                                amounts[field] = sanitizeNumericInput(input, spec, separator)
                            },
                            onPickQuick = { value ->
                                amounts[field] = shown(plainAmount(value, spec.decimals))
                            },
                            onFocused = { activeField = field },
                            focusRequester = focusRequesterFor(field),
                            onMeal = if (withMeal) ({ showMealComposer = true }) else null,
                            onRemove = null,
                            onDone = { focusManager.clearFocus() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            val remainingFields = if (showPrimarySideBySide) fields.drop(2) else fields.toList()
            remainingFields.forEach { field ->
                val spec = amountSpec(field.type, unit)
                val withMeal = field == CarbsField && mealsAvailable
                val isError = parsed[field] == AmountState.Invalid
                val quickValues = history.quickValues[field].orEmpty()

                AmountInputCard(
                    type = field.type,
                    label = fieldName(field),
                    valueText = amounts[field].orEmpty(),
                    unitText = unitLabel(field),
                    isFocused = field == activeField,
                    allowDecimals = spec.decimals > 0,
                    compact = false,
                    errorText = if (isError) {
                        stringResource(
                            R.string.log_entry_out_of_range,
                            shown(plainAmount(spec.min, spec.decimals)),
                            shown(plainAmount(spec.max, spec.decimals))
                        )
                    } else null,
                    mealSummary = mealSummary.takeIf { withMeal && it.isNotEmpty() },
                    quickValues = quickValues,
                    formatQuick = { value ->
                        val amount = shown(plainAmount(value, spec.decimals))
                        if (field.type == LogType.CUSTOM) amount
                        else formatAmount(field.type, amount, unitLabel(field))
                    },
                    onValueChange = { input ->
                        amounts[field] = sanitizeNumericInput(input, spec, separator)
                    },
                    onPickQuick = { value ->
                        amounts[field] = shown(plainAmount(value, spec.decimals))
                    },
                    onFocused = { activeField = field },
                    focusRequester = focusRequesterFor(field),
                    onMeal = if (withMeal) ({ showMealComposer = true }) else null,
                    onRemove = if (!editing && field !in PrimaryFields) ({ removeField(field) }) else null,
                    onDone = { focusManager.clearFocus() }
                )
            }

            // 3. One-tap Add Type Chips (Basal, Finger prick, Custom labels)
            if (!editing) {
                val hasLabel = { field: Field -> labels.labels.isEmpty() || labels.labelFor(field.type) >= 0 }
                val addable = OccasionalFields.filter { it !in fields && hasLabel(it) }
                val customLabels = labels.customLabels.filter { Field(LogType.CUSTOM, it.index) !in fields }
                if (addable.isNotEmpty() || customLabels.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.log_entry_add_type),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            addable.forEach { field ->
                                val type = field.type
                                val usual = history.usualBasal.takeIf { type == LogType.BASAL_INSULIN }
                                AddTypeChip(
                                    type = type,
                                    label = if (usual != null) {
                                        stringResource(
                                            R.string.log_entry_usual_basal,
                                            formatAmount(
                                                type,
                                                shown(plainAmount(usual, amountSpec(type, unit).decimals)),
                                                unitLabel(field)
                                            )
                                        )
                                    } else {
                                        fieldName(field)
                                    },
                                    highlighted = usual != null,
                                    onClick = { addField(field, usual) }
                                )
                            }
                            if (customLabels.isNotEmpty()) {
                                Box {
                                    var menuOpen by remember { mutableStateOf(false) }
                                    AddTypeChip(
                                        type = LogType.CUSTOM,
                                        label = stringResource(R.string.log_entry_other_label),
                                        highlighted = false,
                                        onClick = { menuOpen = true }
                                    )
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        customLabels.forEach { label ->
                                            DropdownMenuItem(
                                                text = { Text(label.name.ifBlank { customFallback }) },
                                                leadingIcon = {
                                                    Icon(
                                                        LogType.CUSTOM.icon,
                                                        contentDescription = null,
                                                        tint = LocalLogbookColors.current.forType(LogType.CUSTOM).primary
                                                    )
                                                },
                                                onClick = {
                                                    menuOpen = false
                                                    addField(Field(LogType.CUSTOM, label.index))
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Note Input + Recent Note Suggestions
            NoteField(
                note = note,
                onNoteChange = { note = it },
                suggestions = history.recentNotes
                    .filter { it != note && (note.isBlank() || it.contains(note.trim(), ignoreCase = true)) },
                onDone = { focusManager.clearFocus() }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        EntryDatePickerDialog(
            initial = customTime ?: System.currentTimeMillis(),
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                customTime = picked
                showDatePicker = false
            }
        )
    }

    if (showTimePicker) {
        EntryTimePickerDialog(
            initial = customTime ?: System.currentTimeMillis(),
            onDismiss = { showTimePicker = false },
            onConfirm = { picked ->
                customTime = picked
                showTimePicker = false
            }
        )
    }

    pendingHighDoseWarning?.let { doseText ->
        AlertDialog(
            onDismissRequest = { pendingHighDoseWarning = null },
            title = { Text(stringResource(R.string.log_entry_high_dose_title)) },
            text = { Text(stringResource(R.string.log_entry_high_dose_body, doseText)) },
            confirmButton = {
                Button(onClick = {
                    pendingHighDoseWarning = null
                    commitSave()
                }) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingHighDoseWarning = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showMealComposer) {
        MealComposer(
            initialItems = mealItems,
            logs = logs,
            onDismiss = { showMealComposer = false },
            onDone = { items, updatedCatalog, carbs ->
                showMealComposer = false
                catalog = updatedCatalog
                mealItems = items
                mealChanged = true
                if (items.isNotEmpty()) {
                    amounts[CarbsField] = shown(plainAmount(carbs, amountSpec(LogType.CARBS, unit).decimals))
                }
                activeField = CarbsField
            }
        )
    }
}

/**
 * Kept for sibling full-screen dialog composers (such as [IngredientDialogs]).
 */
@Suppress("DEPRECATION")
@Composable
internal fun EditorWindowSetup() {
    val view = LocalView.current
    val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            window.attributes = window.attributes.apply {
                fitInsetsTypes = 0
                fitInsetsSides = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightSurface
            isAppearanceLightNavigationBars = lightSurface
        }
    }
}

@Composable
private fun AmountInputCard(
    type: LogType,
    label: String,
    valueText: String,
    unitText: String,
    isFocused: Boolean,
    allowDecimals: Boolean,
    compact: Boolean = false,
    errorText: String?,
    mealSummary: String?,
    quickValues: List<Float>,
    formatQuick: @Composable (Float) -> String,
    onValueChange: (String) -> Unit,
    onPickQuick: (Float) -> Unit,
    onFocused: () -> Unit,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onMeal: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val typeColors = LocalLogbookColors.current.forType(type)
    val hasValue = valueText.isNotEmpty()
    val containerColor = if (hasValue || isFocused) {
        typeColors.container.copy(alpha = 0.42f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = when {
        errorText != null -> MaterialTheme.colorScheme.error
        isFocused -> typeColors.primary
        else -> Color.Transparent
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (compact) 20.dp else 24.dp),
        color = containerColor,
        border = BorderStroke(if (isFocused || errorText != null) 1.5.dp else 0.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 28.dp else 34.dp)
                        .background(typeColors.container, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = type.icon,
                        contentDescription = null,
                        tint = typeColors.primary,
                        modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (onMeal != null) {
                    IconButton(onClick = onMeal, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ListAlt,
                            contentDescription = stringResource(R.string.meal_compose),
                            tint = if (mealSummary != null) typeColors.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (onRemove != null) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.log_entry_remove_type, label),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Native reliable decimal text field
            OutlinedTextField(
                value = valueText,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        text = "0",
                        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                },
                suffix = if (unitText.isNotEmpty()) {
                    {
                        Text(
                            text = unitText,
                            style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = typeColors.primary
                        )
                    }
                } else null,
                trailingIcon = if (!compact && valueText.isNotEmpty()) {
                    {
                        IconButton(onClick = { onValueChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.log_entry_clear_field),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null,
                isError = errorText != null,
                supportingText = if (errorText != null) {
                    { Text(errorText) }
                } else if (mealSummary != null) {
                    { Text(mealSummary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                } else null,
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 21.sp else 24.sp
                ),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = typeColors.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (allowDecimals) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { if (it.isFocused) onFocused() }
            )

            // User's own recent amounts (never hardcoded presets)
            if (quickValues.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickValues.forEach { value ->
                        SuggestionChip(
                            onClick = { onPickQuick(value) },
                            label = {
                                Text(
                                    text = formatQuick(value),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            shape = CircleShape
                        )
                    }
                }
            }
        }
    }
}

private fun sanitizeNumericInput(raw: String, spec: AmountSpec, separator: Char): String {
    val sb = StringBuilder()
    var hasSeparator = false
    var fracDigits = 0
    var intDigits = 0
    for (c in raw) {
        when {
            c.isDigit() -> {
                if (hasSeparator) {
                    if (fracDigits < spec.decimals) {
                        sb.append(c)
                        fracDigits++
                    }
                } else {
                    if (intDigits < spec.maxIntegerDigits) {
                        sb.append(c)
                        intDigits++
                    }
                }
            }
            (c == '.' || c == ',') && spec.decimals > 0 && !hasSeparator -> {
                if (sb.isEmpty()) {
                    sb.append('0')
                    intDigits = 1
                }
                sb.append(separator)
                hasSeparator = true
            }
        }
    }
    return sb.toString()
}

private sealed interface AmountState {
    data object Empty : AmountState
    data object Invalid : AmountState
    data object Incomplete : AmountState
    data class Valid(val value: Float) : AmountState
}

@Composable
private fun EntryTimeRow(
    customTime: Long?,
    onPickDate: () -> Unit,
    onPickTime: () -> Unit,
    onReset: (() -> Unit)?
) {
    val locale = Locale.getDefault()
    val time = customTime ?: System.currentTimeMillis()
    val dateLabel = when (val days = remember(time) { daysBeforeToday(time) }) {
        0 -> stringResource(R.string.logbook_time_today)
        1 -> stringResource(R.string.log_entry_date_yesterday)
        else -> remember(time, locale) {
            DateFormat.getDateInstance(if (days < 300) DateFormat.MEDIUM else DateFormat.LONG, locale).format(time)
        }
    }
    val timeLabel = if (customTime == null) {
        stringResource(R.string.log_entry_time_now)
    } else {
        remember(customTime, locale) { DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(customTime) }
    }
    SpreadRow(spacing = 8.dp, lineSpacing = 0.dp, spread = false) {
        AssistChip(
            onClick = onPickDate,
            label = { Text(dateLabel) },
            shape = CircleShape,
            leadingIcon = {
                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
            }
        )
        AssistChip(
            onClick = onPickTime,
            label = { Text(timeLabel) },
            shape = CircleShape,
            leadingIcon = {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
            }
        )
        if (onReset != null) {
            IconButton(onClick = onReset) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.log_entry_time_reset),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun daysBeforeToday(time: Long): Int {
    fun dayStart(millis: Long) = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    return ((dayStart(System.currentTimeMillis()) - dayStart(time) + DAY_MS / 2) / DAY_MS).toInt()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryDatePickerDialog(
    initial: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val start = remember(initial) { Calendar.getInstance().apply { timeInMillis = initial } }
    val today = remember { Calendar.getInstance() }
    fun utcMidnight(calendar: Calendar) = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
    val latest = remember { utcMidnight(today) }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = utcMidnight(start),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= latest
            override fun isSelectableYear(year: Int) = year <= today.get(Calendar.YEAR)
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = {
                    val selected = state.selectedDateMillis ?: return@TextButton
                    val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = selected }
                    val picked = (start.clone() as Calendar).apply {
                        set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH))
                    }
                    onConfirm(minOf(picked.timeInMillis, System.currentTimeMillis()))
                }
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryTimePickerDialog(
    initial: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val context = LocalContext.current
    val start = remember(initial) { Calendar.getInstance().apply { timeInMillis = initial } }
    val state = rememberTimePickerState(
        initialHour = start.get(Calendar.HOUR_OF_DAY),
        initialMinute = start.get(Calendar.MINUTE),
        is24Hour = android.text.format.DateFormat.is24HourFormat(context)
    )
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = state)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = {
                        val picked = (start.clone() as Calendar).apply {
                            set(Calendar.HOUR_OF_DAY, state.hour)
                            set(Calendar.MINUTE, state.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        if (picked.timeInMillis > System.currentTimeMillis() + 60_000L) {
                            picked.add(Calendar.DAY_OF_MONTH, -1)
                        }
                        onConfirm(picked.timeInMillis)
                    }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTypeChip(
    type: LogType,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val typeColors = LocalLogbookColors.current.forType(type)
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        shape = CircleShape,
        leadingIcon = {
            Icon(
                imageVector = if (highlighted) type.icon else Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(AssistChipDefaults.IconSize)
            )
        },
        colors = if (highlighted) {
            AssistChipDefaults.assistChipColors(
                containerColor = typeColors.container,
                labelColor = typeColors.onContainer,
                leadingIconContentColor = typeColors.primary
            )
        } else {
            AssistChipDefaults.assistChipColors(leadingIconContentColor = typeColors.primary)
        },
        border = if (highlighted) null else AssistChipDefaults.assistChipBorder(enabled = true)
    )
}

@Composable
private fun NoteField(
    note: String,
    onNoteChange: (String) -> Unit,
    suggestions: List<String>,
    onDone: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = note,
            onValueChange = onNoteChange,
            placeholder = { Text(stringResource(R.string.log_entry_note_hint)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Notes, contentDescription = null) },
            trailingIcon = if (note.isNotEmpty()) {
                {
                    IconButton(onClick = { onNoteChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.log_entry_clear_field),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else null,
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth()
        )
        if (suggestions.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { suggestion ->
                    SuggestionChip(
                        onClick = {
                            onNoteChange(suggestion)
                            onDone()
                        },
                        shape = CircleShape,
                        label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }
    }
}

@Composable
private fun formatAmount(type: LogType, shownValue: String, unitText: String): String = when (type) {
    LogType.RAPID_INSULIN, LogType.BASAL_INSULIN -> stringResource(R.string.log_value_insulin, shownValue)
    LogType.CARBS, LogType.MEAL -> stringResource(R.string.log_value_carbs, shownValue)
    else -> stringResource(R.string.log_glucose_value, shownValue, unitText)
}

/** An amount as the user would type it, without a unit; shared with the watch's own screens. */
fun plainAmount(value: Float, decimals: Int): String =
    BigDecimal(value.toDouble()).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private data class LogHistory(
    val quickValues: Map<Field, List<Float>> = emptyMap(),
    val recentNotes: List<String> = emptyList(),
    val usualBasal: Float? = null
)

private const val QUICK_VALUE_COUNT = 4
private const val NOTE_SUGGESTION_COUNT = 6

private fun analyzeHistory(logs: List<LogRecord>, unit: GlucoseUnit, now: Long): LogHistory {
    val since = now - 90 * DAY_MS
    val usage = HashMap<Field, HashMap<Float, Pair<Int, Long>>>()
    val notes = HashMap<String, Triple<String, Int, Long>>()
    for (record in logs) {
        if (record.timestamp < since || record.timestamp > now + HOUR_MS) continue
        val field = when (record.type) {
            LogType.MEAL -> CarbsField
            LogType.CUSTOM -> Field(LogType.CUSTOM, record.nativeLabel ?: -1)
            else -> Field(record.type)
        }
        if (field.type != LogType.BLOOD_GLUCOSE) {
            val decimals = amountSpec(field.type, unit).decimals
            val key = plainAmount(record.value, decimals).toFloat()
            if (key > 0f) {
                val perField = usage.getOrPut(field) { HashMap() }
                val (count, last) = perField[key] ?: (0 to 0L)
                perField[key] = (count + 1) to maxOf(last, record.timestamp)
            }
        }
        val note = record.note.trim()
        if (note.isNotEmpty()) {
            val key = note.lowercase(Locale.getDefault())
            val (shown, count, last) = notes[key] ?: Triple(note, 0, 0L)
            notes[key] = if (record.timestamp >= last) Triple(note, count + 1, record.timestamp) else Triple(shown, count + 1, last)
        }
    }

    val quickValues = usage.mapValues { (_, values) ->
        values.entries
            .sortedWith(compareByDescending<Map.Entry<Float, Pair<Int, Long>>> { it.value.first }.thenByDescending { it.value.second })
            .take(QUICK_VALUE_COUNT)
            .map { it.key }
            .sorted()
    }
    val recentNotes = notes.values
        .sortedWith(compareByDescending<Triple<String, Int, Long>> { it.second }.thenByDescending { it.third })
        .take(NOTE_SUGGESTION_COUNT)
        .map { it.first }

    return LogHistory(quickValues, recentNotes, usualBasal(logs, now))
}

private fun usualBasal(logs: List<LogRecord>, now: Long): Float? {
    val recent = logs.filter { it.type == LogType.BASAL_INSULIN && it.timestamp in (now - 14 * DAY_MS)..now }
    if (recent.isEmpty() || recent.any { it.timestamp > now - 8 * HOUR_MS }) return null
    val nowMinute = minuteOfDay(now)
    val sameSlot = recent.filter {
        val distance = abs(minuteOfDay(it.timestamp) - nowMinute)
        min(distance, 24 * 60 - distance) <= 120
    }
    if (sameSlot.size < 2) return null
    return sameSlot.maxBy { it.timestamp }.value.takeIf { it > 0f }
}

private fun minuteOfDay(millis: Long): Int {
    val calendar = Calendar.getInstance().apply { timeInMillis = millis }
    return calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
}
