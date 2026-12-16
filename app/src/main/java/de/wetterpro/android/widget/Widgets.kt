package de.wetterpro.android.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import de.wetterpro.android.MainActivity
import de.wetterpro.android.R
import de.wetterpro.android.data.model.Place
import de.wetterpro.android.data.model.PollenLevel
import de.wetterpro.android.data.repo.Bundle
import de.wetterpro.android.data.settings.Settings
import de.wetterpro.android.domain.*
import de.wetterpro.android.graph
import de.wetterpro.android.ui.components.sceneOf
import de.wetterpro.android.ui.components.wxIcon
import de.wetterpro.android.ui.screens.overall
import de.wetterpro.android.ui.screens.shown
import de.wetterpro.android.ui.screens.today
import de.wetterpro.android.ui.theme.color
import de.wetterpro.android.work.Notifier
import de.wetterpro.android.work.RefreshWorker
import kotlinx.coroutines.flow.first

class WState(val s: Settings, val place: Place?, val b: Bundle) { val f = Fmt(s) }

private val W = ColorProvider(Color.White); private val S = ColorProvider(Color(0xFFC6D6EA))
private fun st(size: TextUnit, w: FontWeight = FontWeight.Normal, c: ColorProvider = W, a: TextAlign = TextAlign.Start) = TextStyle(c, size, w, textAlign = a)

/** Gemeinsame Basis: liest nur den lokalen Cache, Netzabrufe übernimmt der RefreshWorker. */
abstract class WpWidget(private val route: String) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val g = context.graph; val s = g.settings.flow.first(); val l = g.repo.placeList(); val p = l.firstOrNull { it.id == s.placeId } ?: l.firstOrNull(); val b = p?.let { g.repo.bundle(it.id).first() } ?: Bundle()
        if (p != null && (b.weather == null || System.currentTimeMillis() - b.weather.fetchedAt > 90 * 60_000)) RefreshWorker.now(context)
        provideContent { Frame(context, b, s) { if (p == null) Hint("Öffne WetterPro und wähle einen Ort.") else Body(WState(s, p, b)) } }
    }
    @Composable private fun Frame(c: Context, b: Bundle, s: Settings, content: @Composable () -> Unit) { val sc = sceneOf(b.weather, s.dynamicBackground).scene
        Box(GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_bg)).cornerRadius(24.dp).clickable(actionStartActivity(Intent(c, MainActivity::class.java).putExtra(Notifier.EXTRA_ROUTE, route).setAction("widget.$route").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)))) {
            Image(ImageProvider(background(sc.res)), null, GlanceModifier.fillMaxSize(), ContentScale.Crop); Box(GlanceModifier.fillMaxSize().background(Color(0x80061226))) {}; Box(GlanceModifier.fillMaxSize().padding(14.dp)) { content() } } }
    open fun background(scene: Int) = scene
    @Composable abstract fun Body(st: WState)
}
@Composable private fun Hint(t: String) = Box(GlanceModifier.fillMaxSize(), Alignment.Center) { Text(t, style = st(13.sp, a = TextAlign.Center)) }
@Composable private fun PlaceRow(n: String) = Row(verticalAlignment = Alignment.CenterVertically) { Image(ImageProvider(R.drawable.ic_map_pin), null, GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(W)); Spacer(GlanceModifier.width(4.dp)); Text(n, style = st(13.sp, FontWeight.Medium), maxLines = 1) }
@Composable private fun Ico(id: Int, c: Color, s: androidx.compose.ui.unit.Dp) = Image(ImageProvider(id), null, GlanceModifier.size(s), colorFilter = ColorFilter.tint(ColorProvider(c)))

class CurrentWidget : WpWidget("home") { @Composable override fun Body(st: WState) { val w = st.b.weather ?: return Hint("Wetter wird geladen …"); val h = w.current; val d = w.days.firstOrNull { it.epochDay == Dates.today(w.zone) }; val small = LocalSize.current.height < 130.dp
    Column(GlanceModifier.fillMaxSize()) { PlaceRow(st.place!!.name); Spacer(GlanceModifier.defaultWeight()); Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(st.f.t(h.temp), style = st(if (small) 34.sp else 42.sp, FontWeight.Medium), maxLines = 1); Spacer(GlanceModifier.defaultWeight()); Image(ImageProvider(wxIcon(h.cond, h.isDay)), h.cond.label(h.isDay), GlanceModifier.size(if (small) 42.dp else 52.dp)) }; Spacer(GlanceModifier.defaultWeight()); Text(h.cond.label(h.isDay), style = st(13.sp, FontWeight.Medium), maxLines = 1); Text("${st.f.t(d?.tMin)} / ${st.f.t(d?.tMax)}", style = st(12.sp, c = S), maxLines = 1) } } }

class ShortWidget : WpWidget("home") { @Composable override fun Body(st: WState) { val w = st.b.weather ?: return Hint("Wetter wird geladen …"); val h = w.current; val d = w.days.firstOrNull { it.epochDay == Dates.today(w.zone) }; val now = System.currentTimeMillis() / 1000; val hs = w.hours.filter { it.time > now }.filterIndexed { i, _ -> i % 2 == 0 }.take(5)
    Column(GlanceModifier.fillMaxSize()) { Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Image(ImageProvider(wxIcon(h.cond, h.isDay)), null, GlanceModifier.size(46.dp)); Spacer(GlanceModifier.width(8.dp)); Text(st.f.t(h.temp), style = st(34.sp, FontWeight.Medium)); Spacer(GlanceModifier.width(10.dp)); Column(GlanceModifier.defaultWeight()) { PlaceRow(st.place!!.name); Text("${h.cond.label(h.isDay)}, ${st.f.t(d?.tMin)} / ${st.f.t(d?.tMax)}", style = st(12.sp, c = S), maxLines = 1) } }; Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth()) { hs.forEach { x -> Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) { Text(Dates.time(x.time, w.zone), style = st(11.sp, c = S), maxLines = 1); Image(ImageProvider(wxIcon(x.cond, x.isDay)), null, GlanceModifier.size(26.dp)); Text(st.f.t(x.temp), style = st(13.sp, FontWeight.Medium)) } } } } } }

class ForecastWidget : WpWidget("forecast") { @Composable override fun Body(st: WState) { val w = st.b.weather ?: return Hint("Wetter wird geladen …"); val t = Dates.today(w.zone); val h = w.current
    Column(GlanceModifier.fillMaxSize()) { Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Row(GlanceModifier.defaultWeight()) { PlaceRow(st.place!!.name) }; Image(ImageProvider(wxIcon(h.cond, h.isDay)), null, GlanceModifier.size(24.dp)); Spacer(GlanceModifier.width(5.dp)); Text(st.f.t(h.temp), style = st(18.sp, FontWeight.Medium)) }
        w.days.filter { it.epochDay >= t }.take(5).forEach { d -> Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) { Text(if (d.epochDay == t) "Heute" else Dates.wday(d.epochDay), GlanceModifier.width(46.dp), st(13.sp, FontWeight.Medium), 1); Image(ImageProvider(wxIcon(d.cond)), d.cond.de, GlanceModifier.size(24.dp)); Spacer(GlanceModifier.width(8.dp)); Ico(R.drawable.ic_umbrella, Color(0xFF86CFFF), 13.dp); Spacer(GlanceModifier.width(3.dp)); Text(st.f.pct(d.precipProb), GlanceModifier.defaultWeight(), st(12.sp, c = S), 1); Text("${st.f.t(d.tMin)} / ${st.f.t(d.tMax)}", style = st(13.sp, FontWeight.Medium), maxLines = 1) } } } } }

class PollenWidget : WpWidget("pollen") { override fun background(scene: Int) = R.drawable.bg_partly_day
    @Composable override fun Body(st: WState) { val p = st.b.pollen ?: return Hint("Pollendaten werden geladen …"); val z = st.b.weather?.zone ?: "Europe/Berlin"; val v = p.today(z, st.s.pollenTypes); val i = p.days.indexOfFirst { it.epochDay == Dates.today(z) }; val top = p.days.getOrNull(i)?.values?.filterKeys { it in st.s.pollenTypes }?.entries?.filter { it.value.level > PollenLevel.NONE }?.sortedByDescending { it.value.segments }?.take(2).orEmpty()
        Column(GlanceModifier.fillMaxSize()) { PlaceRow(st.place!!.name); Spacer(GlanceModifier.defaultWeight()); Row(verticalAlignment = Alignment.CenterVertically) { Ico(R.drawable.ic_leaf, v?.level?.color ?: Color(0xFFC6D6EA), 30.dp); Spacer(GlanceModifier.width(8.dp)); Column { Text("Pollen", style = st(12.sp, c = S)); Text(v?.level?.de ?: NA, style = st(19.sp, FontWeight.Medium), maxLines = 1) } }; Spacer(GlanceModifier.defaultWeight()); Row(GlanceModifier.fillMaxWidth()) { repeat(5) { k -> Box(GlanceModifier.defaultWeight().height(6.dp).padding(end = 3.dp)) { Box(GlanceModifier.fillMaxSize().cornerRadius(3.dp).background(if (v != null && k < v.segments) v.level.color else Color(0xFF3A4F6C))) {} } } }; Spacer(GlanceModifier.height(5.dp)); Text(if (v == null) "Keine Daten für heute" else if (top.isEmpty()) "Keine Belastung" else top.joinToString { it.key.de }, style = st(12.sp, c = S), maxLines = 1) } } }

class SnowWidget : WpWidget("snow") { override fun background(scene: Int) = R.drawable.bg_winter
    @Composable override fun Body(st: WState) { val s = st.b.snow ?: return Hint("Schneedaten werden geladen …"); val (d, m) = s.shown()
        Column(GlanceModifier.fillMaxSize()) { PlaceRow(st.place!!.name); Spacer(GlanceModifier.defaultWeight()); Row(verticalAlignment = Alignment.CenterVertically) { Ico(R.drawable.ic_snowflake, Color(0xFF8FE8FF), 32.dp); Spacer(GlanceModifier.width(8.dp)); Column { Text(if (d == null) "Schneehöhe" else if (m) "Gemessen" else "Modellwert", style = st(12.sp, c = S)); Text(st.f.snow(d), style = st(22.sp, FontWeight.Medium), maxLines = 1) } }; Spacer(GlanceModifier.defaultWeight()); Text("Neuschnee 24 h", style = st(12.sp, c = S), maxLines = 1); Text("${st.f.snow(s.expected24h)} erwartet", style = st(13.sp, FontWeight.Medium), maxLines = 1) } } }

class CurrentWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = CurrentWidget() }
class ShortWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = ShortWidget() }
class ForecastWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = ForecastWidget() }
class PollenWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = PollenWidget() }
class SnowWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = SnowWidget() }

object Widgets { suspend fun updateAll(c: Context) { listOf(CurrentWidget(), ShortWidget(), ForecastWidget(), PollenWidget(), SnowWidget()).forEach { w -> runCatching { w.updateAll(c) } } } }
