package com.example.tracker.ui.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import com.example.tracker.R
import com.example.tracker.domain.model.WeightUnit

/** The unit the user picked in Settings; weights are stored in kg and converted only for display. */
val LocalWeightUnit = staticCompositionLocalOf { WeightUnit.KG }

/** [kg] for kilograms, otherwise [lb]: each weight string has a twin for pounds. */
@StringRes
fun WeightUnit.pick(@StringRes kg: Int, @StringRes lb: Int): Int = if (this == WeightUnit.KG) kg else lb

/** A weight without its unit, in the user's unit: "50" or "110.2". */
@Composable
@ReadOnlyComposable
fun weightNumber(kg: Double): String = formatWeight(LocalWeightUnit.current.fromKg(kg), currentLocale())

/** A weight with its unit: "50 kg" or "110.2 lb". */
@Composable
@ReadOnlyComposable
fun weightText(kg: Double): String =
    stringResource(LocalWeightUnit.current.pick(R.string.value_kg, R.string.value_lb), weightNumber(kg))

/** A training volume with its unit, rounded and grouped: "1,250 kg" or "2,756 lb". */
@Composable
@ReadOnlyComposable
fun volumeText(kg: Double): String = stringResource(
    LocalWeightUnit.current.pick(R.string.value_kg, R.string.value_lb),
    formatNumber(LocalWeightUnit.current.fromKg(kg), currentLocale()),
)
