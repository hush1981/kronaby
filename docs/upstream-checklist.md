# Checkliste vor dem Merge-Request an jonassjoh/kronaby

Alles, was dieser Fork gegenüber dem Original hinzufügt (Stand 0.7.6). Ein Haken bedeutet: auf einer echten Uhr
ausprobiert und funktioniert. Abgehakt ist bisher nur, was durch Rückmeldung oder Diagnose-Log vom Apex bzw. Jaguar
belegt ist. „Emulator" heißt: ohne Uhr im Emulator geprüft, auf der Uhr noch offen.

Einzelheiten zu jedem Punkt stehen in [features/more-features.md](features/more-features.md).

## Uhren und Verbindung

- [x] Kronaby Apex (A1003) verbindet sich unter Android 17 (kein MTU-Callback, 5 s warten, dann weiter)
- [x] Apex: alle Gesten aller drei Drücker kommen an
- [x] Apex: `cap` wird gelesen (Hauptzifferblatt, rechts 0–100 und Datum, links 0–24 und Wochentage)
- [x] Ersteinrichtung läuft im Hintergrund zu Ende, wenn die App verlassen wird
- [x] Befehlsliste kommt bei der nächsten Verbindung aus dem Zwischenspeicher
- [x] Jaguar Swiss Watch J929/A: Verbindung, Drücker und Zifferblätter
- [x] Koppeln einer ungekoppelten Uhr direkt aus der App (auf dem Jaguar mit „falsche PIN" gescheitert, danach über die offizielle App gekoppelt)
- [x] Einrichtungsmodus beenden (`onboarding_done`), auch über „Uhr-Einrichtung abschließen"
- [ ] „Uhrzeit jetzt stellen" unter Uhr-Verbindung
- [ ] Apex: Batteriestand aus dem frühen `{error: 22}`
- [ ] Schnelle Reaktion: Drücker reagieren nach dem ersten Druck eine Minute lang schneller; Option „Schnelle Reaktion" dauerhaft
- [ ] Schnellerer Verbindungsaufbau bei geöffneter App (erste 20 s)
- [x] Mehrere Uhren gleichzeitig (Apex und Jaguar), Uhr-Platz entfernen
- [ ] Hintergrundverbindung: Uhr bleibt bei geschlossener App verbunden (Android-Zustimmung)
- [ ] Zeiger-Kalibrierung auf dem Jaguar starten

## Diagnose

- [x] Log mit Verbindungsschritten, GATT-Status und entschlüsseltem `cap`
- [ ] Absturz der letzten Sitzung steht im Log
- [ ] Log nennt den Grund für eine Trennung
- [ ] Log nennt den Grund, wenn Androids Hintergrund-Einrichtung scheitert
- [ ] Log nennt den Grund, wenn eine Benachrichtigung nicht weitergeleitet wurde
- [ ] Log reicht mit 1000 Zeilen deutlich länger zurück
- [ ] „An die Uhr gesendet“: Zeiger, Vibrationen und alle übrigen Befehle der letzten 7 Tage mit Auslöser

## Aktionen

- [ ] Handy „Nicht stören" umschalten (1 Puls = an, 2 = aus)
- [x] Taschenlampe
- [ ] Stoppuhr, Ergebnis auf den Hauptzeigern
- [ ] Timer, endet mit drei Vibrationen
- [ ] Stoppuhr/Timer im Live-Modus (Zeiger jede Sekunde)
- [ ] Würfel
- [ ] Zifferblatt umschalten (Inhalte durchschalten)
- [ ] Wecker stoppen
- [ ] Wecker schlummern
- [ ] Anruf ablehnen, auf Wunsch mit SMS an den Anrufer
- [ ] Uhrzeit als Morsecode
- [ ] Uhr suchen (Uhr-Verbindung): vibriert bis zum Drücker-Druck
- [ ] Kamera öffnen
- [ ] Kamera: Drücker als Auslöser (`triggers`, experimentell)
- [ ] Nächste / vorherige Folie (Bluetooth-Tastatur)
- [ ] Notfall: SMS mit Standort
- [ ] Notfall: Anruf
- [ ] Makro
- [ ] Tasker / Intent senden
- [ ] Tasker-Befehle an die App (Token)
- [ ] Home-Assistant-Dienst aufrufen
- [ ] „Jetzt testen" je Aktion
- [ ] Auswahl von Drücker und Geste zeigt, was frei und was belegt ist
- [ ] Titel für Aktionen, „Vom Drücker entfernen"
- [ ] Katalog als Vorlagen (jeder Tipp erzeugt eine neue Instanz)
- [ ] Raster aller Gesten als Standardansicht; Schalter für die Liste unter Einstellungen → Design
- [ ] Drücker-Profile: jeder Drücker nutzt ein Profil; Auswahl neben dem Drücker auf der Drücker-Seite (im Raster darüber)
- [ ] Aktionsseite: Drücker-Profil wählen, „Auf alle Drücker-Profile spiegeln“ (Warnung, was ersetzt wird)
- [ ] Aktion „Drücker-Profil wechseln“: für alle Drücker oder einen, festes oder nächstes Profil; Zeiger bzw. Pulse als Bestätigung
- [ ] Uhr-Profile (Einstellungen): Drücker-Profil je Drücker oder „Aktuelles behalten“, „Jetzt verwenden“ / „Nicht mehr verwenden“
- [ ] Uhr-Profile: automatisch nach Wochentag/Uhrzeit und Ort; von Hand gewähltes hält, bis sich das Regelergebnis ändert
- [ ] Aktion „Uhr-Profil wechseln“: festes oder nächstes Uhr-Profil, ein Puls je Listenplatz
- [ ] Alte Profile (bis 0.7.34) werden übernommen: Ein-Knopf-Profile als Drücker-Profile, Regeln/Zifferblatt/Wecker als gleichnamiges Uhr-Profil
- [ ] „Entfernen“ einer kopierten Aktion, die ein anderes Profil noch verwendet, nimmt sie nur von den Knöpfen; Kopie und Einstellungen bleiben
- [ ] Zifferblatt je Uhr-Profil (Schalter „Für alle Uhr-Profile gemeinsam“ aus): Wechsel schreibt die drei Zifferblätter, Änderungen landen im verwendeten Uhr-Profil
- [ ] Wecker je Uhr-Profil (Schalter aus): Wechsel schreibt die Wecker, der gespiegelte Handy-Wecker bleibt
- [ ] Spickzettel-Widget auf dem Startbildschirm

## Zifferblatt

- [ ] Temperaturskala 0–100 (100 bei Minute 50)
- [ ] Temperaturskala 0–30 (volle Umdrehung)
- [ ] Weltzeit auf dem 24-Stunden-Subdial
- [ ] Home-Assistant-Sensor auf der 0–100-Skala
- [ ] Tagesfortschritt, Jahresfortschritt und Mondphase auf der 0–100-Skala
- [ ] Luftfeuchtigkeit, Wind und Luftqualität auf der 0–100-Skala
- [ ] Nächster Wecker und nächster Kalendertermin (Zeiger bzw. 24-Stunden-Subdial)
- [x] Uhr auf der Startseite: Hauptzeiger und beide Subdials sofort beim Öffnen (Emulator)

## Benachrichtigungen

- [ ] Zeigerstellung je App
- [ ] Zeigerstellung je Person
- [ ] Vibrationsmuster je App
- [ ] Textfilter je App
- [ ] Erinnern, bis gelesen
- [ ] Mehrere Uhren: Benachrichtigungen und Anrufe nur an der getragenen Uhr
- [ ] Uhr-Profil begrenzt Benachrichtigungen (alles / nur Anrufe / nichts) nach Zeit und Ort
- [x] Stärkere Vibrationen
- [ ] Benachrichtigung wartet bis zu 10 s, wenn die Uhr beschäftigt ist
- [ ] Hinweis „Nur bei geöffneter App" mit Sprung zur Hintergrund-Erlaubnis
- [ ] Kachel „Uhr-Benachrichtigungen" in den Schnelleinstellungen
- [ ] App-Liste öffnet beim zweiten Besuch sofort

## Zeitpläne der Uhr

- [ ] Ruhezeiten folgen „Nicht stören" des Handys (auch Schlafenszeit-Modus)
- [ ] Nächster Handy-Wecker wird in Uhr-Wecker 8 übernommen
- [ ] Übernommener Handy-Wecker steht nicht mehr als löschbarer Wecker in der Liste
- [ ] Wecker an der Uhr stoppen/schlummern stoppt/schlummert den Handy-Wecker
- [ ] „Wecker stoppen" stoppt die Uhr-App, die klingelt (Fossify Clock), über deren Benachrichtigung, ohne eine App zu öffnen
- [ ] Handy-Wecker gestoppt/Schlummern: der Wecker der Uhr hört sofort auf (`alert_assign` ohne Wecker, bis die Uhr fertig ist; Weckerliste neu schreiben hat auf dem Apex nichts beendet)
- [ ] Mehrere Uhren: der Handy-Wecker weckt nur an der getragenen Uhr (zuletzt bewegt)
- [ ] Schrittziel 500–30.000 in 500er-Schritten

## Telefon-Alarme

- [ ] Uhr vergessen: Alarm nach 2 Minuten ohne Verbindung, nicht mehr alle paar Minuten
- [ ] Handy außer Reichweite: Uhr vibriert selbst zweimal bei Verbindungsverlust
- [ ] Uhr-Wecker, Bewegungserinnerung und Schrittziel vibrieren (Vibrations-Slots werden bei jeder Verbindung gesetzt)
- [ ] Handy-Akku schwach: drei Pulse
- [ ] Stündlicher Gong
- [ ] Gong als Morsecode (Stunde als Morse-Ziffern)
- [ ] Trink- und Bewegungserinnerung mit wählbarer Zeigerposition
- [ ] Erinnerungen zu fester Minute („Erste nach"), pünktlich per exaktem Alarm
- [ ] Benachrichtigungen: eine Zahl je App (Stundenzeiger und Impulse, bis 12), Regeln nach Name, Konto oder Stichwort stellen den Minutenzeiger
- [ ] Pünktlicher Gong mit „Wecker & Erinnerungen", auch wenn das Handy schläft (Emulator: Alarm wird exakt gestellt)

## App

- [x] Design AMOLED-Schwarz
- [x] Design Original (folgt Hell/Dunkel des Systems)
- [x] Design Weiß
- [x] Deutsche Übersetzung vollständig
- [x] Einstellungen exportieren und importieren
- [ ] Einstellungen einer anderen Uhr übernehmen
- [ ] Schritt-Verlauf als Balkendiagramm der letzten 14 Tage
- [x] Scrollposition je Seite bleibt erhalten
- [ ] Standort nach Verbindungsverlust auch im Hintergrund
- [ ] Health Connect öffnet unter Android 17 ohne Absturz

## Von Jonas übernommen (0.7.14)

- [ ] Gespeicherte Aktion ohne Drücker bleibt erhalten und steht unter „Keinem Drücker zugewiesen"
- [ ] Eine Liste aller gespeicherten Uhren über alle Uhr-Plätze, Haken an der angezeigten Uhr
- [ ] Uhr-Vorschau: ein einzelnes Subdial sitzt mittig Richtung 6 Uhr

## Von Jonas übernommen (0.7.17)

Stand: Upstream 0.4.1. Der Schalter für das Gesten-Raster bleibt in diesem Fork unter Einstellungen → Design (mit
Beschreibung); Jonas zeigt ihn auf der Drücker-Seite ohne Beschreibung.

- [ ] Schalter ohne Beschreibung zeigt keine leere Unterzeile (`CompanionSwitchRow`)
- [x] README nennt die getesteten Modelle (Sekel A1000-1600, Apex A1003, Jaguar J929/A); Tabelle der getesteten Hardware in `hardware-testing.md`

## Von Jonas übernommen (0.7.31)

Stand: Upstream 0.7.0. Seine Nachbesserungen an den übernommenen PRs 15, 16 und 18.

- [ ] Erinnerungen: still in den Ruhezeiten der Uhr; gleichzeitig fällige nacheinander; warten bis 10 s auf eine beschäftigte Uhr
- [ ] Anruf ablehnen: nicht während eines laufenden Gesprächs; funktioniert auch, während die Uhr für den Anruf vibriert
- [ ] Uhrzeit als Morsecode: Benachrichtigungen warten, solange sie läuft
- [ ] Uhr suchen: der Rest eines gehaltenen Drückers löst keine Aktion aus
- [ ] Zifferblätter: Luftqualität wird nur geladen, wenn sie gezeigt wird; Kalenderzugriff mit Weg in die Android-Einstellungen
- [ ] Einstellungen kopieren: Zeitpläne, Schrittziel und Kamera-Modus der Ziel-Uhr bleiben
- [ ] Makros beachten den Schalter „Aktiviert“ einer Aktion
- [ ] Handy-Akku niedrig und Stundengong: Zeigerstellung (Stunde/Minute 1–12, 0 = aus) nach den Impulsen, danach zurück zur Uhrzeit
- [ ] Diagnose: Protokoll wahlweise 24 Stunden aufbewahren (übersteht Neustart), Datenverkehr mit der Uhr abschaltbar
- [ ] Eigene Hinweise der Uhr: Vibrationsplatz 1–3 wählbar (Bewegung, Schrittziel, Handy außer Reichweite, Wecker); Handy außer Reichweite pausiert bei Dauerabbrüchen; Hinweis bei schwacher Uhrenbatterie mit Zeigerstellung
- [ ] Benachrichtigungsregeln: Text oder je Regel umschaltbar regulärer Ausdruck, Suchbereich je Regel (Name, Text, beides), Abschnitt heißt „Regeln“; gespeicherte Regeln bleiben reguläre Ausdrücke
- [ ] Reguläre Ausdrücke (App- und Anrufregeln) laufen mit Zeitgrenze (0,5 s) abseits der Oberfläche; ein zu langsamer wird gemeldet und bis zur nächsten Regeländerung übersprungen
- [ ] Benachrichtigungen je App: Schalter „Zeiger zeigen die Zahl der App“ (aus = nur Impulse, nichts wird für Regeln gelesen); bestehende Einstellungen zeigen weiter für jede App Zeiger (nur im Fork so, Upstream schaltet Apps ohne Zeiger und Regeln aus)
- [ ] Zeiger nach Benachrichtigung, Erinnerung oder Hinweis (Handy-Akku, Stundengong): Handy bleibt so lange wach, damit die Zeiger pünktlich zurückgehen
- [ ] Pause wird auf der Seite, im Hauptmenü und in der Kachel auch gezeigt, wenn nur Anrufe weitergeleitet werden
- [ ] Eigene Hinweise der Uhr: Hinweistext, dass eine Änderung alle Plätze auf einmal schreibt und ersetzt, was eine andere App eingestellt hat
- [ ] Benachrichtigungen pausieren (30 min bis 8 h oder bis 6 Uhr) auf der Seite, per Drücker-Aktion (1 Impuls = pausiert, 2 = wieder an) und über die Schnelleinstellungs-Kachel beenden
- [ ] Benachrichtigungen je App: „Letzte Benachrichtigung“ mit Grund, „Jetzt an die Uhr senden“, Regeln mit erfundenem Namen/Text ausprobieren
- [ ] Anrufe: Zeigerstellung während des Klingelns, Regeln nach Anrufername (aus der Anruf-Benachrichtigung der Telefon-App) für den Minutenzeiger
- [ ] Hauptmenü: „Verbunden seit“ / „Zuletzt gesehen“, laufende Pause, pausierter Hinweis „Handy außer Reichweite“
- [ ] Berechtigungen auf einer Seite (Einstellungen → Werkzeuge)
- [ ] Akku-Verlauf der Uhr mit Datum des Batteriewechsels (von Hand oder erkannt: wieder normal nach niedrig/kritisch)
- [ ] Verbindungsstatistik in der Diagnose: Abbrüche und Verbindungen je Tag, häufigster Status
- [ ] Diagnose öffnet auch mit 24-Stunden-Protokoll sofort (Seite zeigt die letzten 300 Zeilen); Health Connect „Zugriff verwalten“ stürzt unter Android 17 nicht mehr ab
- [ ] Diagnose „Teilen“ schickt das Protokoll als Datei und stürzt bei großem Protokoll nicht mehr ab
- [ ] Zifferblatt: nach verspäteter Auffrischung (> 38 s) werden ferngesteuerte Zifferblätter kurz auf Uhrzeit und zurück geschaltet (Temperaturzeiger blieb sonst auf 0)
- [ ] Zifferblatt: Auffrischung alle 30 s schreibt nur noch die Werte, `comp_def` nur bei geändertem Modus; Hauptzeiger-Anzeigen (Benachrichtigung) wiederholen die Werte der kleinen Zifferblätter
- [ ] Rückgängig-Leiste nach dem Entfernen von Aktion, Profil, Uhrenprofil, App oder Regel
- [x] Apex: Temperatur auf dem rechten kleinen Zifferblatt bleibt stehen (`remote_data_config` vor den Werten, 0.7.53)
- [ ] Apex: Temperatur bleibt auch ohne die zwei Reste der Fehlersuche stehen (0.7.56: Hauptzeiger-Anzeigen schreiben die kleinen Zifferblätter nicht mehr mit, `comp_def` wieder bei jeder Auffrischung): über 3 Stunden, nach Zeigeranzeige, nach Neuverbindung, nach einer Nacht
- [ ] Korrekturrunde 0.7.57, Benachrichtigungen: „Jetzt an die Uhr senden“ geht auch direkt nach einem Test und während einer Zifferblatt-Auffrischung (wartet bis 10 s auf eine beschäftigte Uhr); getrennte Meldungen „nicht verbunden“ und „beschäftigt“
- [ ] Benachrichtigungen: zweite Benachrichtigung oder Anruf während einer Zeigeranzeige vibriert sofort, neuere Zeiger ersetzen ältere; Anruf-Zeiger bleiben während des Klingelns stehen
- [ ] Benachrichtigungen: „Weitergeleitet“ erst nach angenommenem Schreiben; Erinnerungen an Ungelesenes überstehen eine Neuverbindung; App entfernen nimmt Filter, Muster und Regeln mit (Rückgängig bringt sie zurück); später hinzugefügte Uhr bekommt Benachrichtigungen ohne Neustart
- [ ] Stoppuhr und Timer: Stopp-Druck während der Live-Anzeige zählt; Live-Zeiger auch bei Start über dem letzten Ergebnis; Timer-Ende pünktlich bei schlafendem Handy (exakter Wecker); Deaktivieren beendet einen laufenden Timer
- [ ] Aktionen: Speichern auf inzwischen belegter Geste stürzt nicht ab; Entfernen speichert den Aktiviert-Schalter nicht; Makro wartet bis 10 s auf eine beschäftigte Uhr, entfernter Schritt steht als „(entfernt)“ da
- [ ] Zifferblatt: nach Verbindungsabbruch, App-Ende oder Trennen stehengebliebene Zeiger werden nach der nächsten Verbindung zurückgestellt (alle Modi); Trennen stellt Benachrichtigungszeiger vorher zurück
- [ ] Zifferblatt: fehlgeschlagenes Zeigerschreiben stürzt nicht ab; nicht unterstütztes gespeichertes Zifferblatt führt nicht zur Trennschleife; Sonnenauf-/-untergang auf dem 0–24-Zifferblatt einmal pro Tag
- [ ] Zeitpläne: Handy-Wecker, der eine Woche oder mehr entfernt ist, wird erst innerhalb von 7 Tagen übernommen; Wecker freigeben beendet die Übernahme; Erinnerung um Mitternacht bei Fenster bis 24 Uhr; Pause „Handy außer Reichweite“ endet auch bei schlafendem Handy
- [ ] Handy-Wecker gestoppt: Uhr bleibt still, auch bei geänderter Hinweis-Einstellung oder Neuverbindung
- [ ] Notfall: Druck bei beschäftigter Uhr sendet oder ruft trotzdem; alte oder fehlende Position steht in der SMS; Notrufnummern öffnen die Telefon-App
- [ ] Automation: Sendungen ohne gültiges Token lassen die App nicht abstürzen und fluten das Protokoll nicht; ALARM und WATCH_DND nur für verwaltete Einstellungen; ein Import schaltet Automation nie ein
- [ ] Aktionstitel gehören zur Uhr (bisherige Titel werden je Uhr einmal übernommen); Hintergrund- und Vibrationsschalter wirken sofort auf alle Uhren; ein entfernter Uhren-Platz endet vollständig
- [ ] Verbindung: ein Befehl, der die Verbindung geschlossen hinterlässt, beendet die Sitzung; Trennen während der letzten Einrichtungsschritte verbindet nicht neu
- [ ] Einstellungen: Vergessen sagt, warum es nicht geht; Präsentations-Tastatur fragt nach der Bluetooth-Berechtigung; „Zurückgelassen“ zeigt blockierte Mitteilungen; getipptes Schrittziel wird erst beim Speichern übernommen
- [ ] Stoppuhr: „Drücken, während sie läuft“ wahlweise Stopp oder Pause (nächster Druck setzt fort), auch schnell hintereinander und mit Live-Anzeige
- [ ] Stoppuhr zurücksetzen als eigene Aktion auf einer anderen Geste: drei Impulse, zeigt die letzte Zeit, danach null; auch während der Live-Anzeige
- [ ] Stoppuhr: volle Stunden auf dem rechten kleinen Zifferblatt des Apex (12 Grad je Stunde), danach zeigt es wieder seinen eigenen Wert (z. B. Temperatur)
- [ ] Tasker / Intent: Empfänger-App wählen, Druck kommt nur dort an und bringt %key mit; ohne Empfänger-App wie bisher
- [ ] Handy außer Reichweite: Pause endet auch bei schlafendem Handy (Wecker statt Wachhalten); Timer endet auch ohne „Wecker & Erinnerungen“ höchstens einige Minuten zu spät
- [ ] Ort merken: ein Druck, während die Uhr eine Benachrichtigung zeigt, speichert den Ort trotzdem
- [ ] Home Assistant: getippte, nicht gespeicherte Daten sind nach einem Ausflug auf andere Seiten noch da („Noch nicht gespeichert“)
- [ ] Verbindung: nach Handy-Neustart, App-Update oder Bluetooth aus/an verbindet sich die Uhr ohne Öffnen der App wieder (Temperaturzeiger des Apex fiel sonst nach 2 Stunden auf 0, Benachrichtigungen blieben aus)
- [ ] Verbindung: bricht die Sitzung im Hintergrund ab, verbindet sich die Uhr ohne Öffnen der App wieder, auch ohne Anwesenheitsmeldung von Android; das Protokoll nennt den Grund (0.8.1)
- [ ] Handy-Wecker bei getrennter Uhr ausgeschaltet: verbindet sich die Uhr während des Klingelns, wird ihre Kopie stumm (0.8.1)
- [ ] „Nicht stören“ endet bei getrennter Uhr: nach der Neuverbindung gelten wieder die gespeicherten Ruhezeiten (0.8.1)
- [ ] Apex, stärkere Vibration: 4 und mehr Impulse sind zu spüren, in Gruppen von höchstens 3 (0.8.2)
- [ ] Handy-Wecker gestoppt, Uhr vorher selbst auf Schlummern: sie vibriert zehn Minuten später nicht noch einmal; der nächste Wecker ist wieder zu spüren (0.8.3)
