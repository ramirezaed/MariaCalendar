package com.example.widget.widget

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.action.ActionParameters

val MonthIndexKey = intPreferencesKey("calendar_widget_month_index")

val MonthDeltaKey = ActionParameters.Key<Int>("calendar_widget_month_delta")

const val OPEN_IMPORT_EXTRA = "com.example.widget.extra.OPEN_IMPORT"
const val FOCUS_DATE_EXTRA = "com.example.widget.extra.FOCUS_DATE"

val OpenImportParameter = ActionParameters.Key<Boolean>(OPEN_IMPORT_EXTRA)
val FocusDateParameter = ActionParameters.Key<String>(FOCUS_DATE_EXTRA)
