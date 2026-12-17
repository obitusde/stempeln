// Stempeln-App: Oberflaeche 5.6 - morgens Ort vor dem Stempeln (Standort beim Oeffnen, Auswahl wenn unklar); Angefangen, Pause, Buchungen, Schluss im Status-Band; farbiges Status-Band oben, Plan mit Knopf "Plan löschen"; Status mit Balken, Arbeitszeit (Soll / bereits / fehlt / Schluss), Pause, Ueberstunden,
// Arbeitstage bis zum Arbeitsende, grosser Knopf zeigt Ein/Aus + Ort, Planen, Urlaub, Einstellungen. Rechnet nur, solange sie offen ist.
package io.github.obitusde.stempeln

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.*
import androidx.core.content.FileProvider
import java.io.File
import io.github.obitusde.stempeln.logik.*
import android.annotation.SuppressLint
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class MainActivity : Activity() {
    companion object { const val MAKRO_NOETIG = "5.8" }   // so neu muessen die MacroDroid-Huellen sein
    private lateinit var warnungen: LinearLayout
    private lateinit var statusKarte: LinearLayout
    private lateinit var band: LinearLayout
    private lateinit var planZeile: LinearLayout
    private lateinit var kontoKarte: LinearLayout
    private lateinit var zaehlerKarte: LinearLayout
    private lateinit var stempelTaste: Button
    private lateinit var heuteNichtTaste: Button
    private lateinit var meldung: TextView
    private lateinit var infos: TextView
    private val h = Handler(Looper.getMainLooper())
    // Ort vor dem ersten Einstempeln: nur solange die App offen ist, hoechstens alle 3 min ein Standort
    private var treffer: OrtTreffer? = null
    private var trefferZeit = 0L
    private var sucht = false
    private val tick = object : Runnable { override fun run() { zeigen(); h.postDelayed(this, 30_000) } }
    private val meldungWeg = Runnable { meldung.text = ""; meldung.visibility = View.GONE }
    private val neu = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = zeigen() }

    private val blau = 0xFF1E5BD8.toInt()
    private val gruen = 0xFF1E8E3E.toInt()
    private val orange = 0xFFE37400.toInt()
    private val lila = 0xFF7B1FA2.toInt()
    private val grau = 0xFF5F6368.toInt()
    private val dunkel = 0xFF202124.toInt()

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
    private fun text(groesse: Float, fett: Boolean = false, farbe: Int = dunkel, t: String = "") = TextView(this).apply {
        textSize = groesse; setTextColor(farbe); if (fett) typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(2), 0, dp(2)); text = t
    }
    private fun rund(farbe: Int, radius: Int = 14) = GradientDrawable().apply { cornerRadius = dp(radius).toFloat(); setColor(farbe) }
    private fun taste(t: String, primaer: Boolean = false, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; textSize = 17f; minHeight = dp(56); stateListAnimator = null
        setTextColor(if (primaer) Color.WHITE else blau); if (primaer) typeface = Typeface.DEFAULT_BOLD
        background = RippleDrawable(ColorStateList.valueOf(0x33000000), rund(if (primaer) blau else 0xFFDCE6FA.toInt()), null)
        setOnClickListener { f() }
    }
    private fun paar(a: View, b: View) = LinearLayout(this).apply {
        addView(a, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(0, dp(4), dp(6), dp(4)) })
        addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(6), dp(4), 0, dp(4)) })
    }
    private fun karte() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(14)); background = rund(Color.WHITE, 16)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, dp(10)) }
    }
    /** Zeile "Bezeichnung ........ Wert" */
    private fun zeile(k: LinearLayout, links: String, rechts: String, farbe: Int = dunkel, fett: Boolean = false) =
        k.addView(LinearLayout(this).apply {
            setPadding(0, dp(3), 0, dp(3))
            addView(text(16f, t = links, farbe = grau), LinearLayout.LayoutParams(0, -2, 1f))
            addView(text(16f, fett, farbe, rechts).apply { gravity = Gravity.END })
        })
    private fun chip(k: LinearLayout, t: String, farbe: Int) = k.addView(text(13f, true, Color.WHITE, t).apply {
        background = rund(farbe, 12); setPadding(dp(10), dp(3), dp(10), dp(3))
    }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(6) })

    /** Grosses farbiges Status-Band oben (z. B. EINGESTEMPELT gruen, PAUSE orange). */
    private fun zeigeBand(titel: String, unter: String, farbe: Int) {
        band.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rund(farbe, 16); setPadding(dp(18), dp(14), dp(18), dp(14))
            addView(text(24f, true, Color.WHITE, titel))
            addView(text(16f, false, Color.WHITE, unter))
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(6), 0, dp(4)) })
    }

    private val wt = arrayOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
    private fun datum(d: LocalDate) = "${wt[d.dayOfWeek.value - 1]} ${d.dayOfMonth}.${d.monthValue}."
    private fun datumJahr(d: LocalDate) = datum(d) + d.year
    private fun wiederLos(u: Urlaub) = Waechter.naechsterStart(u.bis.plusDays(1), null, Speicher.einstellungen()).toLocalDate()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Steuerung.kanaele(this)
        warnungen = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        statusKarte = karte(); kontoKarte = karte(); zaehlerKarte = karte()
        band = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        planZeile = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        stempelTaste = taste("Stempeln", true) { stempelnDruecken() }
        heuteNichtTaste = taste("Heute nicht stempeln") { heuteNichtUmschalten() }
        meldung = text(15f, farbe = blau).apply { visibility = View.GONE; setPadding(dp(4), dp(6), dp(4), dp(6)) }
        infos = text(13f, farbe = grau)
        val inhalt = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(20), dp(16), dp(28))
            addView(warnungen); addView(band); addView(planZeile); addView(statusKarte)
            addView(stempelTaste, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
            addView(paar(taste("Stand lesen") { befehl("stand") }, taste("Planen") { planen() }))
            addView(paar(taste("Urlaub") { urlaub() }, taste("Einstellungen") { einstellungen() }))
            addView(heuteNichtTaste, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
            addView(meldung); addView(kontoKarte); addView(zaehlerKarte)
            addView(karte().apply { addView(infos) })
            addView(paar(taste("Skripte aktualisieren") { skripte() }, taste("App aktualisieren") { app() }))
            addView(taste("Protokoll teilen") { protokollTeilen() }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(0xFFEEF1F6.toInt()); addView(inhalt)
            setOnApplyWindowInsetsListener { v, ins ->
                val r = ins.getInsets(WindowInsets.Type.systemBars()); v.setPadding(r.left, r.top, r.right, r.bottom); ins }
        })
        // Android 15 zeichnet bis unter die Statusleiste: dunkle Symbole oben, Inhalt unter die Leiste schieben
        window.insetsController?.setSystemBarsAppearance(WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(neu, IntentFilter(Steuerung.AKTUALISIERT), Context.RECEIVER_NOT_EXPORTED)
        Thread { Steuerung.aktualisieren(applicationContext, "app") }.start()
        h.post(tick)
    }
    override fun onPause() { super.onPause(); h.removeCallbacks(tick); try { unregisterReceiver(neu) } catch (_: Exception) {} }

    /** Meldung unter den Knoepfen, verschwindet nach 60 s. */
    private fun melde(s: String) {
        h.removeCallbacks(meldungWeg); meldung.text = s; meldung.visibility = View.VISIBLE; h.postDelayed(meldungWeg, 60_000)
    }

    /** Ort fuer das erste Einstempeln, wie er auf dem Knopf steht. */
    private fun morgenOrt(l: Lage): String {
        val t = treffer
        return when {
            t != null && t.sicher -> knopf(t.typ) + " (" + t.name + ")"
            t != null && t.typ != null -> knopf(t.typ) + " (" + t.name + ", ungenau – du wählst)"
            t != null -> "Ort unbekannt – nächster: ${t.name}, " + km(t.abstand) + " (du wählst)"
            sucht -> "Ort wird bestimmt …"
            l.zone != null -> knopf(l.zone) + (Steuerung.aktuelleZonenName(this)?.let { " ($it)" } ?: "")
            else -> "Ort unbekannt (du wählst)"
        }
    }
    private fun km(m: Int) = if (m < 1000) "$m m" else String.format(java.util.Locale.GERMAN, "%.1f km", m / 1000.0)

    @SuppressLint("MissingPermission")
    private fun standortHolen() {
        if (sucht || System.currentTimeMillis() - trefferZeit < 180_000) return
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        sucht = true
        try {
            LocationServices.getFusedLocationProviderClient(this)
                .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { loc ->
                    sucht = false; trefferZeit = System.currentTimeMillis()
                    if (loc != null) treffer = ortFuer(loc.latitude, loc.longitude, loc.accuracy.toInt(), Speicher.orte())
                    zeigen() }
                .addOnFailureListener { sucht = false; trefferZeit = System.currentTimeMillis(); zeigen() }
        } catch (e: Exception) { sucht = false; trefferZeit = System.currentTimeMillis() }
    }

    /** Grosser Knopf: morgens mit dem angezeigten (oder gewaehlten) Ort, sonst wie bisher (Knopf vom Morgen). */
    private fun stempelnDruecken() {
        val z = Waechter.heute(Steuerung.lage(this))
        if (z.buch > 0) { befehl("stempeln"); return }
        val t = treffer
        if (t != null && t.sicher) { mitKnopf(t.typ!!, t.name); return }
        val typen = listOf("HO", "HUB", "SS")
        val orte = Speicher.orte()
        AlertDialog.Builder(this)
            .setTitle("Wo bist du?" + (t?.let { " (nächster bekannter Ort: ${it.name}, ${km(it.abstand)})" } ?: ""))
            .setItems(typen.map { knopf(it) + (orte.firstOrNull { o -> o.typ == it }?.let { o -> " (${o.name})" } ?: "") }.toTypedArray()) { _, i ->
                val typ = typen[i]
                mitKnopf(typ, orte.filter { it.typ == typ }.minByOrNull { if (t != null && it.name == t.name) 0 else 1 }?.name ?: "") }
            .setNegativeButton("Abbrechen", null).show()
    }

    /** Einstempeln mit genau diesem Knopf: knopf.txt fuer die Skripte (gilt 5 min), alte Erinnerung verwerfen. */
    private fun mitKnopf(typ: String, name: String) {
        Speicher.schreib("knopf.txt", "K_TYP=$typ\nK_NAME='${name.replace("'", "")}'\nK_ZEIT=${Steuerung.epoch()}\n")
        Speicher.loesch("vorschlag.txt")
        Steuerung.makro(this, "stempeln")
        melde("Einstempeln · ${knopf(typ)}" + (if (name.isNotEmpty()) " ($name)" else "") + " läuft – danach kommst du hierher zurück")
    }

    /** Nur fuer heute: alles ruht (Erinnerungen, Ortszonen, Plan). Nochmal tippen = wieder einschalten. */
    private fun heuteNichtUmschalten() {
        val heute = LocalDate.now(Regeln.ZONE)
        if (Speicher.heuteAus(this) == heute) {
            Speicher.setzeHeuteAus(this, null); melde("Heute wird wieder erinnert")
        } else {
            Speicher.setzeHeuteAus(this, heute); Speicher.setzePlan(this, null); Steuerung.planStellen(this)
            getSystemService(android.app.NotificationManager::class.java).cancel(Steuerung.ID_ERINNERUNG)
            melde("Heute wird nicht erinnert und nicht automatisch gestempelt – nur noch auf deinen Tipp")
        }
        Thread { Steuerung.aktualisieren(applicationContext, "heute-nicht") }.start(); zeigen()
    }

    private fun befehl(b: String) {
        Steuerung.makro(this, b)
        melde(if (b == "stand") "Stand lesen läuft – danach kommst du hierher zurück" else "Stempeln läuft – danach kommst du hierher zurück")
    }

    private fun zeigen() {
        pruefeRechte()
        statusKarte.removeAllViews(); kontoKarte.removeAllViews(); zaehlerKarte.removeAllViews(); band.removeAllViews(); planZeile.removeAllViews()
        if (!Speicher.zugriff()) { statusKarte.addView(text(18f, true, t = "Zugriff auf Dateien fehlt (oben erlauben)")); infos.text = ""; return }
        val l = Steuerung.lage(this)
        val se = l.e
        val z = Waechter.heute(l)
        if (z.buch == 0 && Waechter.istArbeitstag(l.jetzt.toLocalDate(), Speicher.urlaub(this))) standortHolen()
        stempelTaste.text = if (z.buch == 0) "Einstempeln · " + morgenOrt(l) else Anzeige.naechstes(l, Steuerung.aktuelleZonenName(this)).text
        val heute = l.jetzt.toLocalDate()
        val u = Speicher.urlaub(this)
        val k = statusKarte
        val heuteAus = l.heuteAus == l.jetzt.toLocalDate()
        heuteNichtTaste.text = if (heuteAus) "Heute wieder stempeln" else "Heute nicht stempeln"
        if (heuteAus) zeigeBand("HEUTE NICHT STEMPELN", "Alles ruht bis Mitternacht: keine Erinnerungen, kein Plan. Morgen läuft wieder alles normal.", 0xFF6D4C41.toInt())
        val ortText = { t: String? -> if (t.isNullOrEmpty()) "" else " · " + knopf(t) }

        if (z.buch == 0 && u != null && u.umfasst(heute)) {
            zeigeBand("URLAUB", "bis ${datum(u.bis)} (letzter Urlaubstag) · am ${datum(wiederLos(u))} geht es wieder los", lila)
            k.addView(text(15f, farbe = grau, t = "Bis dahin ruht alles: keine Erinnerungen, kein Standort."))
        } else if (z.buch == 0 && !Waechter.istArbeitstag(heute, u)) {
            zeigeBand("FREI", "heute kein Arbeitstag · nächster: ${datum(Waechter.naechsterStart(heute, u, se).toLocalDate())}", grau)
            k.addView(text(15f, farbe = grau, t = "Heute passiert nichts."))
        } else {
            val g = Anzeige.tag(l)
            val voll = g.fehlt == 0
            val pauseText = Anzeige.pause(l)
            val pauseLaeuft = pauseText?.startsWith("Pause läuft") == true
            when {
                z.buch == 0 -> zeigeBand("NOCH NICHT EINGESTEMPELT", "Ort: " + morgenOrt(l) + " · Erinnerung ab ${hhmm(se.start(heute))}", 0xFF546E7A.toInt())
                z.status == "IN" -> zeigeBand("EINGESTEMPELT", "seit ${z.letzte}" + ortText(z.ort) +
                    if (voll) " · Soll erreicht" else " · noch ${Anzeige.lang(g.fehlt)} · Schluss ${g.schluss?.let { hhmm(it) } ?: "–"}", gruen)
                pauseLaeuft -> zeigeBand("PAUSE", pauseText!!.removePrefix("Pause läuft "), orange)
                voll -> zeigeBand("FEIERABEND", "ausgestempelt um ${z.letzte}" + ortText(z.ort) + if (g.mehr > 0) " · +${Anzeige.lang(g.mehr)}" else "", 0xFF0B6B2B.toInt())
                else -> zeigeBand("AUSGESTEMPELT", "seit ${z.letzte}" + ortText(z.ort) + " · noch ${Anzeige.lang(g.fehlt)} offen", 0xFFC62828.toInt())
            }
            k.addView(text(30f, true, if (voll) gruen else blau,
                if (voll) "Soll erreicht" + (if (g.mehr > 0) " (+${Anzeige.lang(g.mehr)})" else "") else "noch ${Anzeige.lang(g.fehlt)}"))
            k.addView(Balken(this).apply { anteil = g.bereits.toFloat() / g.soll; farbe = if (voll) gruen else if (z.status == "IN") blau else 0xFF8AA6E0.toInt() },
                LinearLayout.LayoutParams(-1, dp(18)).apply { setMargins(0, dp(8), 0, dp(4)) })
            k.addView(text(13f, farbe = grau, t = "${Anzeige.lang(g.bereits)} von ${Anzeige.lang(g.soll)} · ${g.bereits * 100 / g.soll} %"))
            k.addView(View(this), LinearLayout.LayoutParams(-1, dp(8)))
            Anzeige.angefangen(l)?.let { zeile(k, "Angefangen", hhmm(it), dunkel, true) }
            Anzeige.pauseZeile(l)?.let { (a, b) -> zeile(k, a, b, if (a == "Pause läuft") orange else dunkel, true) }
            zeile(k, "Arbeitszeit Soll", Anzeige.lang(g.soll))
            zeile(k, "Bereits gearbeitet", Anzeige.lang(g.bereits))
            zeile(k, "Fehlt noch", if (voll) "nichts" else Anzeige.lang(g.fehlt), if (voll) gruen else dunkel, true)
            zeile(k, "Voraussichtlich Schluss", g.schluss?.let { hhmm(it) } ?: "jetzt", if (voll) gruen else blau, true)
            if (g.hinweis != "wenn du durcharbeitest") k.addView(text(13f, farbe = grau, t = g.hinweis))
            Anzeige.buchungen(l).ifEmpty { null }?.let { k.addView(text(14f, farbe = grau, t = "Buchungen heute: $it").apply { setPadding(0, dp(8), 0, 0) }) }
            if (u != null) k.addView(text(14f, farbe = lila, t = "Urlaub eingetragen: ${datum(u.von)} bis ${datum(u.bis)} (letzter Urlaubstag)"))
        }
        // geplantes Stempeln: gut sichtbar oben, mit Knopf zum Loeschen
        Speicher.plan(this)?.let { p ->
            planZeile.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL; background = rund(0xFFDCE6FA.toInt(), 14); setPadding(dp(14), dp(6), dp(6), dp(6))
                addView(text(16f, true, blau, "⏰ Geplantes Stempeln um %02d:%02d".format(p.hour, p.minute)), LinearLayout.LayoutParams(0, -2, 1f))
                addView(Button(this@MainActivity).apply {
                    text = "Plan löschen"; isAllCaps = false; textSize = 15f; stateListAnimator = null; setTextColor(Color.WHITE)
                    background = RippleDrawable(ColorStateList.valueOf(0x33000000), rund(0xFFC62828.toInt(), 12), null)
                    setOnClickListener { Speicher.setzePlan(this@MainActivity, null); Steuerung.planStellen(this@MainActivity); melde("Plan gelöscht – es wird nicht automatisch gestempelt"); zeigen() }
                })
            }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(6)) })
        }

        // Ueberstunden (Saldo der Stempelseite, bis gestern)
        val kk = kontoKarte
        val kt = Speicher.konto()
        val s = kt?.let { minutenOderNull(it.solde) }
        if (kt != null && s != null) {
            kk.addView(LinearLayout(this).apply {
                addView(text(17f, true, t = "Überstunden"), LinearLayout.LayoutParams(0, -2, 1f))
                addView(text(22f, true, if (s >= 0) gruen else orange, Anzeige.lang(s)))
            })
            val soll = se.sollAm(heute)
            kk.addView(text(15f, farbe = grau, t = "= ${Anzeige.tage(s, soll)} Arbeitstage zu ${Anzeige.lang(soll)} (Stand bis gestern)"))
            val wann = LocalDateTime.ofInstant(Instant.ofEpochSecond(kt.lese), ZoneId.of("Europe/Zurich"))
            kk.addView(text(13f, farbe = grau, t = "Stempelseite gelesen: " + (if (wann.toLocalDate() == heute) "heute " else datum(wann.toLocalDate()) + " ") +
                "%02d:%02d".format(wann.hour, wann.minute)))
        } else kk.addView(text(15f, farbe = grau, t = "Überstunden: noch nicht gelesen – „Stand lesen“ tippen"))

        // Arbeitstage bis zum letzten Arbeitstag (heute zaehlt mit, ohne Wochenenden und Waadtlaender Feiertage)
        val n = Anzeige.arbeitstage(heute, se.ende)
        zaehlerKarte.addView(LinearLayout(this).apply {
            addView(text(17f, true, t = "Noch Arbeitstage"), LinearLayout.LayoutParams(0, -2, 1f))
            addView(text(22f, true, blau, "$n"))
        })
        zaehlerKarte.addView(text(14f, farbe = grau, t = "bis zum letzten Arbeitstag ${datumJahr(se.ende)} – heute mitgezählt, ohne Wochenenden und Feiertage"))

        infos.text = listOfNotNull(
            Speicher.naechster(this).ifEmpty { null },
            "Version: App ${appVersion()} · Skripte ${Speicher.skriptVersion() ?: "fehlen"} · Makros ${Speicher.makroVersion() ?: "unbekannt (noch kein Lauf mit 5.0)"}",
            "Shizuku: " + if (Steuerung.shizukuLaeuft()) "läuft" else "läuft nicht (MacroDroid kann dann nicht tippen)",
        ).joinToString("\n")
    }

    private fun appVersion() = packageManager.getPackageInfo(packageName, 0).versionName ?: "?"

    private fun pruefeRechte() {
        warnungen.removeAllViews()
        fun warn(t: String, f: () -> Unit) = warnungen.addView(taste("⚠ $t") { f() }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
        // gemeinsame Version: Skripte muessen zur App passen, Makros mindestens MAKRO_NOETIG
        val sv = Speicher.skriptVersion()
        if (Speicher.zugriff() && sv != appVersion()) warn("Skripte ${sv ?: "fehlen"} passen nicht zur App ${appVersion()} – hier tippen zum Aktualisieren") { skripte() }
        val mv = Speicher.makroVersion()
        if (Speicher.zugriff() && mv != null && Aktualisieren.istNeuer(MAKRO_NOETIG, mv)) warn("Makros $mv sind zu alt – in MacroDroid „Stempeln“ und „Stempeln Stand“ $MAKRO_NOETIG aus Drive importieren") {
            melde("Drive-Ordner „Badging Automation“: Stempeln-$MAKRO_NOETIG.macro und Stempeln-Stand-$MAKRO_NOETIG.macro in MacroDroid importieren, alte Stempel-Makros löschen") }
        if (!Speicher.zugriff()) warn("Zugriff auf alle Dateien erlauben (für Download/stempeln)") {
            startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))) }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            warn("Benachrichtigungen erlauben") { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            warn("Standort erlauben (nur morgens für die Ankunft)") { requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 2) }
        else if (checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED)
            warn("Standort: „Immer zulassen“ wählen") { requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 3) }
    }

    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        Thread { Steuerung.aktualisieren(applicationContext, "rechte") }.start(); zeigen()
    }

    // ---------- Planen ----------
    private fun planSetzen(t: LocalDateTime) {
        if (!t.isAfter(Steuerung.jetzt())) { melde("Die Uhrzeit ist schon vorbei"); return }
        Speicher.setzePlan(this, t); Steuerung.planStellen(this)
        melde("Geplant: Stempeln um %02d:%02d – Handy dann entsperrt lassen oder entsperren".format(t.hour, t.minute)); zeigen()
    }

    private fun planen() {
        val j = Steuerung.jetzt().withSecond(0).withNano(0); val heute = j.toLocalDate()
        val plan = Speicher.plan(this)
        val wahl = mutableListOf<Pair<String, () -> Unit>>("in 15 min" to { planSetzen(j.plusMinutes(15)) }, "in 30 min" to { planSetzen(j.plusMinutes(30)) },
            "in 35 min" to { planSetzen(j.plusMinutes(35)) },
            "in 45 min" to { planSetzen(j.plusMinutes(45)) }, "in 1 h" to { planSetzen(j.plusHours(1)) },
            "um 17:00" to { planSetzen(heute.atTime(17, 0)) }, "um 17:30" to { planSetzen(heute.atTime(17, 30)) },
            "Uhrzeit wählen …" to { TimePickerDialog(this, { _, hh, mm -> planSetzen(heute.atTime(LocalTime.of(hh, mm))) }, j.hour, j.minute, true).show() })
        if (plan != null) wahl += "Plan löschen (%02d:%02d)".format(plan.hour, plan.minute) to {
            Speicher.setzePlan(this, null); Steuerung.planStellen(this); melde("Plan gelöscht"); zeigen() }
        AlertDialog.Builder(this).setTitle("Heute später stempeln")
            .setItems(wahl.map { it.first }.toTypedArray()) { _, i -> wahl[i].second() }
            .setNegativeButton("Zurück", null).show()
    }

    // ---------- Urlaub ----------
    private fun tagWaehlen(titel: String, hinweis: String, start: LocalDate, ab: LocalDate, weiter: String, fertig: (LocalDate) -> Unit) {
        val w = DatePicker(this).apply {
            minDate = ab.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            updateDate(start.year, start.monthValue - 1, start.dayOfMonth)
        }
        AlertDialog.Builder(this).setTitle(titel).setMessage(hinweis).setView(w)
            .setPositiveButton(weiter) { _, _ -> fertig(LocalDate.of(w.year, w.month + 1, w.dayOfMonth)) }
            .setNegativeButton("Zurück", null).show()
    }

    private fun urlaubEintragen() {
        val h = LocalDate.now(Regeln.ZONE)
        tagWaehlen("Erster Urlaubstag", "An welchem Tag beginnt dein Urlaub?", h, h, "Weiter") { von ->
            tagWaehlen("Letzter Urlaubstag", "Den LETZTEN Tag eintragen, an dem du frei hast – nicht den Tag, an dem du wieder arbeitest.",
                von, von, "Speichern") { bis ->
                val u = Urlaub(von, bis)
                Speicher.setzeUrlaub(this, u)
                melde("Urlaub ${datum(von)} bis ${datum(bis)} eingetragen – am ${datum(wiederLos(u))} geht es wieder los")
                Thread { Steuerung.aktualisieren(applicationContext, "urlaub") }.start(); zeigen()
            }
        }
    }

    private fun urlaub() {
        val u = Speicher.urlaub(this) ?: return urlaubEintragen()
        AlertDialog.Builder(this).setTitle("Urlaub")
            .setMessage("Eingetragen: ${datum(u.von)} bis ${datum(u.bis)} (letzter Urlaubstag).\nAm ${datum(wiederLos(u))} geht es wieder los. In der Zeit ruht alles.")
            .setPositiveButton("Ändern") { _, _ -> urlaubEintragen() }
            .setNeutralButton("Löschen") { _, _ ->
                Speicher.setzeUrlaub(this, null); melde("Urlaub gelöscht")
                Thread { Steuerung.aktualisieren(applicationContext, "urlaub") }.start(); zeigen() }
            .setNegativeButton("Zurück", null).show()
    }

    // ---------- Einstellungen (Datei Download/stempeln/einstellungen.txt, auch die Skripte lesen sie) ----------
    private fun speichern(e: Einstellungen, was: String) {
        if (!Speicher.setzeEinstellungen(e)) { melde("Konnte Einstellungen nicht speichern (Zugriff auf Dateien?)"); return }
        melde("Gespeichert: $was")
        Thread { Steuerung.aktualisieren(applicationContext, "einstellungen") }.start()
        zeigen(); einstellungen()
    }

    private fun einstellungen() {
        val e = Speicher.einstellungen()
        val heute = LocalDate.now(Regeln.ZONE)
        val tage = e.hoTage.sortedBy { it.value }.joinToString(", ") { wt[it.value - 1] }.ifEmpty { "keine" }
        val punkte = listOf<Pair<String, () -> Unit>>(
            "Arbeitszeit pro Tag: ${Anzeige.lang(e.sollAm(heute))}" + (if (e.soll.size > 1) " (${e.soll.size} Einträge)" else "") to { arbeitszeit(e) },
            "Letzter Arbeitstag: ${datumJahr(e.ende)}" to {
                tagWaehlen("Letzter Arbeitstag", "Dein letzter Arbeitstag (er zählt noch mit).", e.ende, heute, "Speichern") { d ->
                    speichern(e.copy(ende = d), "letzter Arbeitstag ${datumJahr(d)}") } },
            "Pause zu Hause / HUB: ${e.pauseKurz} min" to { minuten("Pause zu Hause / HUB", e.pauseKurz) { speichern(e.copy(pauseKurz = it), "Pause zu Hause / HUB $it min") } },
            "Pause SUR SITE: ${e.pauseSS} min" to { minuten("Pause SUR SITE", e.pauseSS) { speichern(e.copy(pauseSS = it), "Pause SUR SITE $it min") } },
            "Home-Office-Tage: $tage" to { hoTage(e) },
            "Erinnerung ab (Home-Office-Tage): ${hhmm(e.startHO)}" to { uhr(e.startHO) { speichern(e.copy(startHO = it), "Erinnerung Home-Office-Tage ab ${hhmm(it)}") } },
            "Erinnerung ab (Bürotage): ${hhmm(e.startBuero)}" to { uhr(e.startBuero) { speichern(e.copy(startBuero = it), "Erinnerung Bürotage ab ${hhmm(it)}") } },
            "Mittagspause-Erinnerung Home Office: ${hhmm(e.mittagHO)}" to { uhr(e.mittagHO) { speichern(e.copy(mittagHO = it), "Mittagspause-Erinnerung Home Office ${hhmm(it)}") } },
            "Mittagspause-Erinnerung HUB / SUR SITE: ${hhmm(e.mittag)}" to { uhr(e.mittag) { speichern(e.copy(mittag = it), "Mittagspause-Erinnerung HUB / SUR SITE ${hhmm(it)}") } },
            "Erinnerung wiederholen alle: ${e.wdh} min" to { minuten("Erinnerung wiederholen alle", e.wdh) { speichern(e.copy(wdh = it), "Wiederholung alle $it min") } },
            "Keine Erinnerungen nach: ${hhmm(e.abend)}" to { uhr(e.abend) { speichern(e.copy(abend = it), "keine Erinnerungen nach ${hhmm(it)}") } },
        )
        AlertDialog.Builder(this).setTitle("Einstellungen")
            .setItems(punkte.map { it.first }.toTypedArray()) { _, i -> punkte[i].second() }
            .setNegativeButton("Zurück", null).show()
    }

    private fun uhr(alt: Int, fertig: (Int) -> Unit) =
        TimePickerDialog(this, { _, hh, mm -> fertig(hh * 60 + mm) }, alt / 60, alt % 60, true).show()

    /** Zahl in Minuten eingeben (1-240). */
    private fun minuten(titel: String, alt: Int, fertig: (Int) -> Unit) {
        val f = EditText(this).apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; setText(alt.toString()); setSelection(text.length) }
        AlertDialog.Builder(this).setTitle(titel).setMessage("Minuten:").setView(f)
            .setPositiveButton("Speichern") { _, _ ->
                val n = f.text.toString().trim().toIntOrNull()
                if (n == null || n !in 1..240) melde("Bitte eine Zahl von 1 bis 240 eingeben") else fertig(n) }
            .setNegativeButton("Zurück") { _, _ -> einstellungen() }.show()
    }

    private fun hoTage(e: Einstellungen) {
        val namen = arrayOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag")
        val an = BooleanArray(5) { java.time.DayOfWeek.of(it + 1) in e.hoTage }
        AlertDialog.Builder(this).setTitle("Home-Office-Tage").setMultiChoiceItems(namen, an) { _, i, x -> an[i] = x }
            .setPositiveButton("Speichern") { _, _ ->
                val t = (0..4).filter { an[it] }.map { java.time.DayOfWeek.of(it + 1) }.toSet()
                speichern(e.copy(hoTage = t), "Home-Office-Tage " + t.sortedBy { it.value }.joinToString(", ") { wt[it.value - 1] }.ifEmpty { "keine" }) }
            .setNegativeButton("Zurück") { _, _ -> einstellungen() }.show()
    }

    /** Arbeitszeit pro Tag mit "gueltig ab": Liste, neuen Wert ab Datum, Eintrag loeschen. */
    private fun arbeitszeit(e: Einstellungen) {
        val heute = LocalDate.now(Regeln.ZONE)
        val eintraege = e.soll.sortedBy { it.first }
        val zeilen = eintraege.mapIndexed { i, (ab, m) ->
            (if (i == 0) "von Anfang an" else "ab ${datumJahr(ab)}") + ": ${Anzeige.lang(m)}" + (if (m == e.sollAm(heute) && !ab.isAfter(heute) && eintraege.getOrNull(i + 1)?.first?.isAfter(heute) != false) "  (gilt jetzt)" else "")
        } + "Neue Arbeitszeit ab Datum …"
        AlertDialog.Builder(this).setTitle("Arbeitszeit pro Tag")
            .setItems(zeilen.toTypedArray()) { _, i ->
                if (i == eintraege.size) {
                    tagWaehlen("Neue Arbeitszeit gültig ab", "Ab welchem Tag gilt die neue Arbeitszeit?", heute, heute.minusYears(1), "Weiter") { ab ->
                        dauer(e.sollAm(ab)) { m -> speichern(e.copy(soll = (eintraege.filter { it.first != ab } + (ab to m)).sortedBy { it.first }),
                            "Arbeitszeit ${Anzeige.lang(m)} ab ${datumJahr(ab)}") } }
                } else if (i == 0) {
                    dauer(eintraege[0].second) { m -> speichern(e.copy(soll = listOf(eintraege[0].first to m) + eintraege.drop(1)), "Arbeitszeit ${Anzeige.lang(m)}") }
                } else {
                    val (ab, m) = eintraege[i]
                    AlertDialog.Builder(this).setTitle("Ab ${datumJahr(ab)}: ${Anzeige.lang(m)}")
                        .setPositiveButton("Ändern") { _, _ -> dauer(m) { n -> speichern(e.copy(soll = eintraege.map { if (it.first == ab) ab to n else it }), "Arbeitszeit ${Anzeige.lang(n)} ab ${datumJahr(ab)}") } }
                        .setNeutralButton("Löschen") { _, _ -> speichern(e.copy(soll = eintraege.filter { it.first != ab }), "Eintrag ab ${datumJahr(ab)} gelöscht") }
                        .setNegativeButton("Zurück") { _, _ -> arbeitszeit(e) }.show()
                }
            }
            .setNegativeButton("Zurück") { _, _ -> einstellungen() }.show()
    }

    /** Arbeitszeit eingeben als Stunden:Minuten, z. B. 8:25 */
    private fun dauer(alt: Int, fertig: (Int) -> Unit) {
        val f = EditText(this).apply { setText(hm(alt)); setSelection(text.length) }
        AlertDialog.Builder(this).setTitle("Arbeitszeit pro Tag").setMessage("Stunden:Minuten, z. B. 8:25 (ohne Pause)").setView(f)
            .setPositiveButton("Speichern") { _, _ ->
                val m = minutenOderNull(f.text.toString())
                if (m == null || m !in 60..720) melde("Bitte als Stunden:Minuten eingeben, z. B. 8:25") else fertig(m) }
            .setNegativeButton("Zurück") { _, _ -> einstellungen() }.show()
    }

    /** Protokoll der letzten 7 Tage (Download/stempeln/log, Textdateien, nur Text) als eine Datei teilen. */
    private fun protokollTeilen() {
        val dateien = Speicher.datei("log").listFiles { f -> f.name.endsWith(".txt") }?.sortedBy { it.name } ?: emptyList()
        if (dateien.isEmpty()) { melde("Noch kein Protokoll – erst nach einem Lauf mit Skripten ab 5.8"); return }
        try {
            val d = File(cacheDir, "update"); d.mkdirs()
            val f = File(d, "protokoll.txt")
            f.writeText(dateien.joinToString("\n") { "===== ${it.name} =====\n" + it.readText() })
            val uri = FileProvider.getUriForFile(this, "$packageName.dateien", f)
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Protokoll teilen"))
        } catch (e: Exception) { melde("Protokoll konnte nicht geteilt werden: ${e.message}") }
    }

    // ---------- Aktualisieren ----------
    private fun skripte() {
        melde("Skripte werden geladen …")
        Thread {
            val r = try { Aktualisieren.skripte() } catch (e: Exception) { "Fehler: ${e.message}" }
            runOnUiThread { melde(r); zeigen() }
        }.start()
    }

    private fun app() {
        melde("Suche neue App-Version …")
        Thread {
            try {
                val n = Aktualisieren.neueApp()
                val alt = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
                if (n == null || !Aktualisieren.istNeuer(n.version, alt)) { runOnUiThread { melde("App v$alt ist aktuell") }; return@Thread }
                if (!packageManager.canRequestPackageInstalls()) {
                    runOnUiThread { melde("Bitte erlauben, dass diese App Apps installieren darf, dann nochmal tippen")
                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) }
                    return@Thread
                }
                runOnUiThread { melde("Lade App v${n.version} …") }
                Aktualisieren.appInstallieren(this, n)
            } catch (e: Exception) { runOnUiThread { melde("Fehler: ${e.message}") } }
        }.start()
    }
}
