package com.messledger.app.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.messledger.app.MainActivity
import com.messledger.app.data.Config
import com.messledger.app.data.ConfigDataStore
import com.messledger.app.data.MealRecord
import com.messledger.app.data.MealType
import com.messledger.app.data.MessLedgerDatabase
import com.messledger.app.data.ThemeMode
import com.messledger.app.data.VacationRange
import com.messledger.app.domain.BillingEngine
import com.messledger.app.ui.theme.MessColors
import com.messledger.app.ui.theme.Palettes
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

private val MEAL_TYPE_KEY = ActionParameters.Key<String>("MEAL_TYPE")

private fun fixedColor(color: Color): ColorProvider = object : ColorProvider {
    override fun getColor(context: Context): Color = color
}

/** One resolved set of widget colours, so the widget matches the app. */
private data class WidgetPalette(
    val background: Color,
    val card: Color,
    val text: Color,
    val secondary: Color,
    val tertiary: Color,
    val eaten: Color,
    val skipped: Color,
    val gold: Color
)

/** The widget uses the same resolved palette as the journal, not a copy. */
private fun paletteFor(colors: MessColors): WidgetPalette = WidgetPalette(
    background = colors.background,
    card = colors.surface,
    text = colors.textPrimary,
    secondary = colors.textSecondary,
    tertiary = colors.textTertiary,
    eaten = colors.success,
    skipped = colors.warning,
    gold = colors.brass
)

class MessGlanceWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val configStore = ConfigDataStore(context)
        val config = configStore.configFlow.first()
        val themeMode = configStore.themeModeFlow.first()
        val paletteSettings = configStore.paletteFlow.first()
        val vacations = configStore.vacationsFlow.first()

        val systemDark = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val isDark = when (themeMode) {
            ThemeMode.SYSTEM -> systemDark
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

        val dao = MessLedgerDatabase.getDatabase(context).messLedgerDao()
        val today = LocalDate.now()
        val (cycleStart, cycleEnd) = cycleRange(today)
        val cycleRecords = dao.getMealsBetweenOnce(cycleStart.toString(), cycleEnd.toString())

        val todayMap = cycleRecords
            .filter { it.date == today.toString() }
            .associateBy { it.mealType }

        val lastElapsed = if (today.isBefore(cycleEnd)) today else cycleEnd
        val byDate = cycleRecords.groupBy { LocalDate.parse(it.date) }

        var rebatesUsed = 0.0
        var cycleTotal = 0f
        var guests = 0
        var daysElapsed = 0
        var day = cycleStart
        while (!day.isAfter(lastElapsed)) {
            val dayMap = byDate[day].orEmpty().associateBy { it.mealType }
            rebatesUsed += skippedUnits(day, dayMap, config, vacations)
            if (!BillingEngine.isVacation(day, vacations)) {
                guests += byDate[day].orEmpty().sumOf { it.guestCount }
            }
            cycleTotal += BillingEngine.dayLiability(day, dayMap, config, vacations)
            daysElapsed++
            day = day.plusDays(1)
        }

        val choice = Palettes.resolve(paletteSettings)
        val palette = paletteFor(if (isDark) choice.dark else choice.light)

        provideContent {
            WidgetContent(
                palette = palette,
                vacations = vacations,
                today = today,
                todayMap = todayMap,
                rebatesUsed = rebatesUsed,
                allowance = config.allowedMisses,
                cycleTotal = cycleTotal,
                daysElapsed = daysElapsed,
                guests = guests,
                config = config,
                openIntent = Intent(context, MainActivity::class.java)
            )
        }
    }
}

@Composable
private fun WidgetContent(
    palette: WidgetPalette,
    vacations: List<VacationRange>,
    today: LocalDate,
    todayMap: Map<MealType, MealRecord>,
    rebatesUsed: Double,
    allowance: Int,
    cycleTotal: Float,
    daysElapsed: Int,
    guests: Int,
    config: Config,
    openIntent: Intent
) {
    val rule = BillingEngine.ruleFor(today, config, vacations)
    val batch = if (today.dayOfMonth in 3..17) "Batch 1" else "Batch 2"
    val remaining = (allowance - rebatesUsed).coerceAtLeast(0.0)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.background)
            .cornerRadius(16.dp)
            .padding(12.dp)
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openIntent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = today.format(DateTimeFormatter.ofPattern("EEE, d MMM")),
                    style = TextStyle(
                        color = fixedColor(palette.text),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    ),
                    maxLines = 1
                )
                Text(
                    text = "$batch · day $daysElapsed",
                    style = TextStyle(
                        color = fixedColor(palette.tertiary),
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
            }
            Text(
                text = "₹%.0f".format(cycleTotal),
                style = TextStyle(
                    color = fixedColor(palette.gold),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Rebates ${formatUnits(remaining)}/$allowance",
                style = TextStyle(
                    color = fixedColor(palette.secondary),
                    fontSize = 11.sp
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            if (guests > 0) {
                Text(
                    text = "$guests guest${if (guests == 1) "" else "s"}",
                    style = TextStyle(
                        color = fixedColor(palette.gold),
                        fontSize = 10.sp
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
            }
            Text(
                text = "${formatUnits(rebatesUsed)} used",
                style = TextStyle(
                    color = fixedColor(palette.tertiary),
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (rule.breakfast) {
                MealToggle(
                    label = "B",
                    detail = "0.5",
                    eaten = todayMap[MealType.BREAKFAST]?.status ?: true,
                    mealType = MealType.BREAKFAST,
                    palette = palette,
                    modifier = GlanceModifier.defaultWeight()
                )
            } else {
                ClosedMeal(
                    label = "B",
                    palette = palette,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))
            if (rule.lunchPortions > 0) {
                MealToggle(
                    label = "L",
                    detail = "%.1f".format(rule.lunchPortions.toDouble()),
                    eaten = todayMap[MealType.LUNCH]?.status ?: true,
                    mealType = MealType.LUNCH,
                    palette = palette,
                    modifier = GlanceModifier.defaultWeight()
                )
            } else {
                ClosedMeal(
                    label = "L",
                    palette = palette,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))

            if (!rule.dinner) {
                ClosedMeal(
                    label = "D",
                    palette = palette,
                    modifier = GlanceModifier.defaultWeight()
                )
            } else {
                MealToggle(
                    label = "D",
                    detail = "1.0",
                    eaten = todayMap[MealType.DINNER]?.status ?: true,
                    mealType = MealType.DINNER,
                    palette = palette,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        }
    }
}

@Composable
private fun MealToggle(
    label: String,
    detail: String,
    eaten: Boolean,
    mealType: MealType,
    palette: WidgetPalette,
    modifier: GlanceModifier = GlanceModifier
) {
    val tint = if (eaten) palette.eaten else palette.skipped
    val background = tint.copy(alpha = if (palette.background.luminance() > 0.5f) 0.16f else 0.24f)

    Box(
        modifier = modifier
            .height(38.dp)
            .background(background)
            .cornerRadius(8.dp)
            .clickable(
                onClick = actionRunCallback<ToggleMealAction>(
                    parameters = actionParametersOf(MEAL_TYPE_KEY to mealType.name)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = TextStyle(
                    color = fixedColor(tint),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                maxLines = 1
            )
            Text(
                text = if (eaten) detail else "skip",
                style = TextStyle(
                    color = fixedColor(tint),
                    fontSize = 9.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ClosedMeal(
    label: String,
    palette: WidgetPalette,
    modifier: GlanceModifier = GlanceModifier
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .background(palette.card)
            .cornerRadius(8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = TextStyle(
                    color = fixedColor(palette.tertiary),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            Text(
                text = "closed",
                style = TextStyle(
                    color = fixedColor(palette.tertiary),
                    fontSize = 9.sp
                )
            )
        }
    }
}

class ToggleMealAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val mealTypeStr = parameters[MEAL_TYPE_KEY] ?: return
        val mealType = MealType.valueOf(mealTypeStr)

        val today = LocalDate.now()
        val configStore = ConfigDataStore(context)
        val config = configStore.configFlow.first()
        val vacations = configStore.vacationsFlow.first()
        val rule = BillingEngine.ruleFor(today, config, vacations)
        val served = when (mealType) {
            MealType.BREAKFAST -> rule.breakfast
            MealType.LUNCH -> rule.lunchPortions > 0
            MealType.DINNER -> rule.dinner
        }
        if (!served) return

        val dao = MessLedgerDatabase.getDatabase(context).messLedgerDao()
        val current = dao.getMeal(today.toString(), mealType)
        val currentStatus = current?.status ?: true // Default is true (eaten)

        dao.logMeal(today.toString(), mealType, !currentStatus, System.currentTimeMillis())

        MessGlanceWidget().update(context, glanceId)
    }
}

private fun cycleRange(date: LocalDate): Pair<LocalDate, LocalDate> {
    val startMonth = if (date.dayOfMonth < 3) date.minusMonths(1) else date
    val start = startMonth.withDayOfMonth(3)
    val end = start.plusMonths(1).minusDays(1)
    return start to end
}

private fun skippedUnits(
    date: LocalDate,
    records: Map<MealType, MealRecord>,
    config: Config,
    vacations: List<VacationRange> = emptyList()
): Double {
    val rule = BillingEngine.ruleFor(date, config, vacations)
    var units = 0.0
    if (rule.breakfast && records[MealType.BREAKFAST]?.status == false) units += 0.5
    if (rule.lunchPortions > 0 && records[MealType.LUNCH]?.status == false) {
        units += rule.lunchPortions
    }
    if (rule.dinner && records[MealType.DINNER]?.status == false) units += 1.0
    return units
}

private fun formatUnits(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)

private fun Color.luminance(): Float =
    0.2126f * red + 0.7152f * green + 0.0722f * blue
