# Stempeln / Stand: neuen Stand lesen, Buchung pruefen, Zustand fuer den Waechter speichern, Meldung, zum Schluss die App zeigen
# Konnte Stempeln beim ersten Lesen nicht tippen (Seite nicht bereit), wird hier auf der neu geoeffneten Seite getippt (zweiter Versuch)
lauf
jetzt
cp $B/seite-roh.txt "$D/seite-nach.txt" 2>/dev/null
elemente "$D/seite-nach.txt" > "$D/elemente-nach.txt"
stand "$D/elemente-nach.txt"
seite_art "$D/seite-nach.txt"
[ "$SEITE" = clock ] || { STATUS="?"; PRES=""; }
t "Seite nachher: $SEITE ($U) Status=$STATUS Praesenz=$PRES Letzte=$LETZTE Buchungen=$BUCH Pause=$PAUSE Agenda=$AGENDA"
A_AKTION=keine; A_STATUS="?"; A_TYP=""; A_NAME=""; A_TEXT=""; A_KORR=""; A_PRES=""; A_LETZTE=""; A_BUCH=0; A_PAUSE=0; A_WUNSCH=""; A_VLABEL=""; A_LISTE=""
[ -f "$D/aktion.txt" ] && . "$D/aktion.txt"
Z_DATUM=""; Z_ORT=""; Z_NAME=""; [ -f $B/zustand.txt ] && . $B/zustand.txt
[ "$Z_DATUM" = "$HEUTE" ] || { Z_ORT=""; Z_NAME=""; }
ort "$LAT" "$LON"
GUT=0; [ -n "$PRES" ] && [ "$STATUS" != "?" ] && GUT=1
# Konto-Werte der Seite fuer die App (nur bei echt gelesener Seite)
[ $GUT = 1 ] && { echo "K_DATUM=$HEUTE"; echo "K_LESE=$EPOCH"; echo "K_SOLDE=$K_SOLDE"; echo "K_JOUR=$K_JOUR"; echo "K_RATT=$K_RATT"; echo "K_HS=$K_HS"; echo "K_PRES=$PRES"; } > $B/konto.txt
VERM=""; NACHLESEN=0
# Nachlesen nach einem Tipp (von einem frueheren Lauf angefordert, gilt 5 min)
NL_ERW=""; NL_ZAHL=0; NL_ZEIT=0; [ -f $B/nachlesen.txt ] && . $B/nachlesen.txt
[ $(( EPOCH - ${NL_ZEIT:-0} )) -lt 300 ] || { NL_ERW=""; NL_ZAHL=0; rm -f $B/nachlesen.txt; }
# zweiter Versuch: beim ersten Lesen war die Seite nicht bereit
if [ "$A_AKTION" = nochmal ]; then
  if [ $GUT = 1 ]; then
    WUNSCH=$A_WUNSCH; V_LABEL=$A_VLABEL; ZWEIT=1
    . $S/tipp.sh
    A_AKTION=$AKTION; A_TEXT=$ERGT; A_KORR=$KORR; A_TYP=$KTYP; A_NAME=$KNAME
    if [ "$AKTION" = tipp ]; then
      A_STATUS=$STATUS; A_PRES=$PRES; A_LETZTE=$LETZTE; A_BUCH=$BUCH; A_PAUSE=$PAUSE; A_LISTE=$LISTE
      VERM="Stempelseite kam erst beim zweiten Oeffnen"; GUT=0
      sleep 3
    fi
  else
    A_AKTION=keine; A_TEXT="Stempelseite auch beim zweiten Oeffnen nicht bereit - nichts getippt, bitte selbst stempeln"
  fi
fi
# Nach einem Tipp nicht nachlesbar (z. B. Handy gesperrt): Stand annehmen, damit der Waechter nicht falsch erinnert
if [ $GUT = 0 ] && [ "$A_AKTION" = tipp ] && [ -n "$A_PRES" ]; then
  if [ -z "$VERM" ]; then
    if sperrbild "$D/seite-nach.txt" || [ "$(gesperrt)" != 0 ]; then VERM="Handy war gesperrt"
    elif [ "$SEITE" != clock ]; then VERM="Chrome zeigte danach eine andere Seite"
    elif [ "$HALB" = 1 ]; then VERM="Seite nicht fertig geladen"
    else VERM="Seite nicht gelesen"; fi
  fi
  PRES=$A_PRES; LETZTE=$(hm $NOW); LISTE="$A_LISTE $LETZTE"; BUCH=$(( A_BUCH + 1 )); PAUSE=$A_PAUSE
  if [ "$A_STATUS" = IN ]; then STATUS=OUT
  else STATUS=IN; la=$(minuten "${A_LETZTE:-0:00}")
    [ $la -ge 660 ] && [ $la -le 870 ] && [ $NOW -gt $la ] && PAUSE=$(( PAUSE + NOW - la )); fi
  t "angenommen ($VERM): Status=$STATUS Praesenz=$PRES Letzte=$LETZTE"
fi
if [ -n "$PRES" ] && [ "$STATUS" != "?" ]; then
  # Knopf merken, mit dem eingestempelt wurde (fuers Ausstempeln)
  case "$A_AKTION" in
    tipp) Z_ORT=$A_TYP; Z_NAME=$A_NAME ;;
    manuell) Z_ORT=""; Z_NAME="" ;;
    *) if [ -z "$Z_ORT" ] && [ "$STATUS" = IN ]; then wahl EIN; Z_ORT=$KTYP; Z_NAME=$KNAME; fi ;;
  esac
  { echo "Z_DATUM=$HEUTE"; echo "Z_STATUS=$STATUS"; echo "Z_PRES=$PRES"; echo "Z_LESE=$EPOCH"; echo "Z_LETZTE=$LETZTE"; echo "Z_BUCH=$BUCH"
    echo "Z_ORT=$Z_ORT"; echo "Z_NAME='$Z_NAME'"; echo "Z_PAUSE=$PAUSE"; echo "Z_ZEITEN='${LISTE# }'"; } > $B/zustand.txt
  ZL=""; [ -n "$Z_ORT" ] && ZL=" - $(label "$Z_ORT")"
  REST=$(( SOLL - PRES ))
  if [ "$STATUS" = IN ]; then
    PZU=0; [ $PAUSE = 0 ] && [ $NOW -lt 870 ] && PZU=$(pause_fuer "$Z_ORT")
    if [ $REST -gt 0 ]; then INFO="heute $(hm $PRES) - noch $(hm $REST) -> fertig um $(hm $(( (NOW + REST + PZU) % 1440 )))"
      [ $PZU -gt 0 ] && INFO="$INFO (mit $PZU min Pause)"
    else INFO="heute $(hm $PRES) - Soll $(hm $SOLL) schon voll"; fi
    KOPF="Eingestempelt${LETZTE:+ $LETZTE}$ZL"
  else
    if [ $REST -gt 0 ]; then INFO="heute $(hm $PRES) - noch $(hm $REST) offen"
      L2=$(minuten "${LETZTE:-0:00}")
      PZ=$(pause_fuer "$Z_ORT")
      [ $L2 -ge 660 ] && [ $L2 -le 870 ] && INFO="$INFO
Pause $PZ min bis $(hm $(( L2 + PZ )))"
    else INFO="heute $(hm $PRES) - Feierabend"; fi
    KOPF="Ausgestempelt${LETZTE:+ $LETZTE}"
    [ "$A_AKTION" = tipp ] && KOPF="$KOPF - $(label "$A_TYP")"
  fi
  ART=problem
  if [ -n "$NL_ERW" ] && [ "$A_AKTION" != tipp ]; then
    if [ "$STATUS" = "$NL_ERW" ]; then
      rm -f $B/nachlesen.txt; ART=ok; MELD="$KOPF (Buchung beim $NL_ZAHL. Nachlesen bestaetigt)
$INFO"; t "Nachlesen $NL_ZAHL: bestaetigt ($STATUS)"
    elif [ "$NL_ZAHL" -lt 3 ]; then
      NL_ZAHL=$(( NL_ZAHL + 1 )); printf 'NL_ERW=%s\nNL_ZAHL=%s\nNL_ZEIT=%s\n' "$NL_ERW" "$NL_ZAHL" "$NL_ZEIT" > $B/nachlesen.txt
      NACHLESEN=1; ART=hinweis; MELD="Buchung noch nicht sichtbar - ich lese gleich nochmal nach ($NL_ZAHL. Nachlesen)"; t "Nachlesen: noch $STATUS, neuer Versuch"
    else
      rm -f $B/nachlesen.txt; MELD="ACHTUNG: gebucht sollte $NL_ERW sein, die Seite zeigt aber nach 3 Nachlesen weiter $STATUS ($KOPF). Bitte auf der Stempelseite pruefen!"; t "Nachlesen: nicht bestaetigt"
    fi
  elif [ -n "$VERM" ]; then MELD="$A_TEXT getippt - $VERM, Buchung nicht nachgeprueft. Gemerkt:
$KOPF
$INFO"
  elif [ "$A_AKTION" = tipp ] && [ "$STATUS" = "$A_STATUS" ]; then
    # Buchung kommt manchmal erst verzoegert auf die Seite: App liest in ein paar Sekunden nochmal nach (bis 3x)
    if [ "$A_STATUS" = IN ]; then NL_ERW=OUT; else NL_ERW=IN; fi
    printf 'NL_ERW=%s\nNL_ZAHL=1\nNL_ZEIT=%s\n' "$NL_ERW" "$EPOCH" > $B/nachlesen.txt
    NACHLESEN=1; ART=hinweis; MELD="$A_TEXT getippt - Buchung noch nicht sichtbar, ich lese gleich nochmal nach"; t "Stand unveraendert nach Tipp ($STATUS) - Nachlesen 1 angefordert"
  elif [ "$A_AKTION" = manuell ] && [ "$STATUS" != "$A_STATUS" ]; then ART=ok; MELD="$KOPF (von Hand)
$INFO"
  elif [ -n "$A_KORR" ]; then MELD="$A_TEXT - Stand gemerkt:
$KOPF
$INFO"
  elif [ -n "$A_TEXT" ] && [ "$A_AKTION" != tipp ]; then MELD="$A_TEXT
$KOPF - $INFO"
  else ART=ok; MELD="$KOPF
$INFO"; fi
  # gemerkte Erinnerung passt nicht mehr zum Stand -> Waechter fragt neu
  rm -f $B/vorschlag.txt
else
  ART=problem
  if sperrbild "$D/seite-nach.txt"; then MELD="Handy war gesperrt - Stand nicht gelesen, bitte selbst pruefen"
  elif [ "$SEITE" != clock ]; then MELD="Stempelseite nicht erreicht (Chrome zeigte ${U:-eine andere Seite}) - Stand nicht gelesen, bitte selbst pruefen"
  elif [ "$HALB" = 1 ]; then MELD="Stempelseite nicht fertig geladen - Stand nicht gelesen, bitte selbst pruefen"
  else MELD="Stempelseite nicht gelesen - bitte selbst pruefen"; fi
  [ "$A_AKTION" = tipp ] && MELD="$A_TEXT getippt, aber danach: $MELD"
  [ "$A_AKTION" = keine ] && [ -n "$A_TEXT" ] && MELD=$A_TEXT
  [ "$SEITE" = mobil ] && MELD="Chrome zeigt die Handy-Ansicht (z. B. nach Android-Desktop-Modus), auch nach Chrome-Neustart - nichts getippt. Bitte lange auf das Chrome-Symbol, App-Info, Beenden erzwingen, dann nochmal stempeln"
fi
t "Meldung: $MELD"
note "$MELD" "Stempeln" stempeln $ART
rm -f $B/lock.txt
app_melden
rm -f $B/knopf.txt
if [ "$NACHLESEN" = 1 ]; then nachlesen_melden; else tab_zu; fi
zurueck
