# ZnyprFit Datenschutzerklärung

**Version 1.0 — gültig ab 10.11.2026**

> Entwurf des Entwicklers, kein Anwalt. Mit **[pro]** markierte Punkte sollte eine deutsche Anwältin oder ein Anwalt vor der Veröffentlichung prüfen. Diese Hinweise und die [pro]-Markierungen nach der Prüfung von der öffentlichen Seite entfernen.

Diese Erklärung gilt für die Android-App **ZnyprFit** (Paket `app.znypr.gymtrack`, früher „GymTrack“) und diese Website.

## Kurzfassung

- ZnyprFit funktioniert **offline**. Kein Konto, keine Werbung, keine Analyse, kein Tracking.
- Die Play-Version hat **keine Internet-Berechtigung**. Die separate Testversion Release Check sucht beim Öffnen höchstens einmal täglich auf GitHub Releases nach Updates. Eine manuelle Suche ist jederzeit möglich. GitHub erhält Verbindungsdaten wie deine IP-Adresse. Trainings- und Reparaturdaten werden nicht übermittelt. Die automatische Suche lässt sich in den Einstellungen deaktivieren. Android fragt vor der Installation nach. Ein von dir gewählter Dateianbieter kann Exporte online synchronisieren.
- Die App speichert deine Trainings lokal. Du kannst eine automatische Zusammenfassung aktivieren. Wir als Entwickler erhalten sie nicht.
- Android kann deine Daten in **deinem eigenen Google-Konto** sichern (automatische Sicherung). Du kannst das ausschalten.
- Du kannst Backup- und CSV-Dateien exportieren. Diese Dateien gehören dir, und du entscheidest, wohin sie gehen.

Wenn sich abgeschlossene Trainings ändern, speichert die App automatisch bis zu sieben vollständige Sicherungen im privaten Gerätespeicher. Sie können Notizen und gelöschte Einträge enthalten. Unter Einstellungen → Daten kannst du die Sicherungen pausieren. Die Deinstallation löscht lokale Kopien. Exportiere Sicherungen separat zum Schutz bei Geräteverlust. Optionale Anstrengungsangaben und Gerätevergleiche werden lokal verarbeitet. Je nach Android-Einstellung kann der optionale Sperrbildschirm-Timer vorgeschlagene Wiederholungen und Gewichte in Benachrichtigungen anzeigen.

## 1. Verantwortlicher

ZnyprFit wird von einer Einzelperson in Deutschland veröffentlicht:

ZnyprFit — [NAME — vom Inhaber einzutragen]
[ADDRESS — to be filled by the owner]
E-Mail: [znyprfitness@gmail.com](mailto:znyprfitness@gmail.com)

Weitere Angaben im [Impressum](IMPRESSUM.md). **[pro]** Prüfen, ob der Entwickler überhaupt „Verantwortlicher“ im Sinne der DSGVO ist, da keine personenbezogenen Daten bei ihm ankommen.

## 2. Welche Daten die App verarbeitet

Alles, was du eingibst, bleibt im privaten Speicher der App auf deinem Handy:

- Trainings: Datum und Uhrzeit, Übungen, Sätze, Wiederholungen, Gewichte und Einheiten;
- deine Notizen und Erkenntnisse zu einem Training (sie können z. B. Befinden oder eine Verletzung enthalten, wenn du das notierst);
- deine Kategorien und ihre Farben;
- App-Einstellungen (z. B. dunkles Design, 24-Stunden-Uhr, Standard-Gewichtseinheit, Rundung);
- die Startzeit eines laufenden Trainings-Timers.

Trainingsdaten und Notizen können **Gesundheitsdaten** sein (Art. 9 DSGVO). Auch deshalb verlassen sie dein Gerät nie über uns.

ZnyprFit erhebt **nicht**: deinen Namen, deine E-Mail-Adresse, deinen Standort, Kontakte, Fotos, Gerätekennungen, die Werbe-ID, Nutzungsstatistiken oder Absturzberichte. Es gibt keine Fremd-SDKs für Werbung, Analyse oder Tracking.

## 3. Wo deine Daten gespeichert sind

- **Auf deinem Handy**, im privaten Speicher der App. Andere Apps können ihn nicht lesen.
- **Automatische Android-Sicherung** (siehe Abschnitt 4) in deinem eigenen Google-Konto, wenn die Sicherung auf deinem Handy aktiv ist.
- **Dateien, die du exportierst** (siehe Abschnitt 5), dort, wo du sie speicherst.

Es gibt keinen ZnyprFit-Server. Wir haben keine Kopie deiner Daten.

## 4. Automatische Android-Sicherung (Auto Backup)

ZnyprFit erlaubt die eingebaute Android-Sicherung, damit dein Verlauf beim Handywechsel oder Zurücksetzen nicht verloren geht. Das ist eine Funktion von Android und deinem Google-Konto, kein Dienst, den wir betreiben.

- **Was gesichert wird:** die Trainingsdatenbank und deine Einstellungen. Der laufende Timer, ein neu berechenbarer Statistik-Zwischenspeicher und alte CSV-Kopien sind ausgeschlossen.
- **Wohin:** in den Sicherungsspeicher **deines eigenen Google-Kontos** oder bei der Übertragung direkt auf dein neues Handy. Wir haben keinen Zugriff darauf.
- **Verschlüsselung:** Ab Android 12 erlaubt ZnyprFit die Cloud-Sicherung nur, wenn dein Handy eine Displaysperre hat; die Sicherung ist dann mit deiner Displaysperre Ende-zu-Ende-verschlüsselt. Unter Android 9–11 verschlüsselt Google sie Ende-zu-Ende, wenn eine Displaysperre eingerichtet ist. Unter Android 8 verschlüsselt Google sie, aber nicht Ende-zu-Ende.
- **Wiederherstellung:** Installierst du ZnyprFit auf einem Handy mit demselben Google-Konto, stellt Android die Daten automatisch wieder her.
- **Ausschalten:** in den Systemeinstellungen deines Handys (meist *Einstellungen → Google → Sicherung*). Für die Sicherung in deinem Google-Konto gelten Googles eigene Datenschutzbestimmungen.

## 5. Backup- und CSV-Dateien, die du exportierst

In den Einstellungen der App kannst du ein Backup in einer Datei (`.gymtrack-backup`) erstellen oder CSV-Dateien exportieren.

- Diese Dateien enthalten deine Trainings, Notizen und (bei Backups) deine Einstellungen.
- Sie sind **nicht verschlüsselt**. Wer die Datei hat, kann sie lesen.
- Du entscheidest, wo du sie speicherst oder wohin du sie sendest (z. B. Handyspeicher, Cloud-Speicher, Messenger). Dort gelten die jeweiligen Datenschutzbestimmungen. ZnyprFit lädt sie nicht selbst irgendwohin hoch.
- Bewahre sie sicher auf und lösche Kopien, die du nicht mehr brauchst.

### Optionale Trainingsübersicht für Assistenten

Die Funktion ist standardmäßig ausgeschaltet. Unter Settings → Data → Assistant summary kannst du eine neue Textdatei auswählen. Die App aktualisiert sie beim Öffnen und bei Änderungen am abgeschlossenen Trainingsverlauf. Sie enthält die letzten 90 abgeschlossenen Trainings mit Datum, Uhrzeiten, Kategorien, Übungsnamen, Anzahl der Sätze und besten Sätzen. Freitextnotizen und Sicherungskopien sind ausgeschlossen. Die Zugriffsberechtigung bleibt auf diesem Gerät.

Ein Anbieter wie Google Drive kann die Datei hochladen. Personen und verbundene Assistenten mit Zugriff können die Datei gemäß ihren eigenen Bedingungen lesen. Wähle einen privaten Ordner. Beim Ausschalten gibt die App den Schreibzugriff auf und beendet die Aktualisierungen. Lösche die Datei bei Bedarf separat beim Anbieter.

## 6. Kontakt per E-Mail

Wenn du uns schreibst, z. B. für Support oder Feedback, erhalten wir deine E-Mail-Adresse und den Inhalt deiner Nachricht. Wir nutzen sie nur, um dir zu antworten und die App zu verbessern. Rechtsgrundlage: Art. 6 Abs. 1 lit. b DSGVO (deine Anfrage) oder Art. 6 Abs. 1 lit. f DSGVO (unser Interesse, zu antworten und die App zu verbessern). Wir löschen die E-Mails, wenn die Sache erledigt ist, sofern keine gesetzliche Aufbewahrungspflicht besteht. Unser E-Mail-Postfach liegt bei Google (Gmail); Google verarbeitet diese E-Mails als unser Anbieter. **[pro]** Formulierung zu Gmail als Anbieter und zu einer möglichen Übermittlung außerhalb der EU prüfen.

Ein geplanter „Feedback senden“-Knopf in der App öffnet nur deine eigene E-Mail-App mit einer vorausgefüllten Nachricht (z. B. der App-Version). Es wird nichts gesendet, solange du nicht selbst auf Senden tippst. *(Noch nicht ausgeliefert.)*

## 7. Google Play

Du lädst ZnyprFit über Google Play herunter. Google verarbeitet dabei Daten für den Store, die Installation und Play-Console-Statistiken wie Installationen und Absturzberichte aus Android Vitals, nach Googles eigener Datenschutzerklärung. Wir sehen dort nur zusammengefasste, anonyme Statistiken. **[pro]** Diese Beschreibung der Play-Console-Daten bestätigen.

## 8. Diese Website

Diese Website wird über **GitHub Pages** (GitHub, Inc., USA) bereitgestellt. Beim Aufruf verarbeitet GitHub technische Daten wie deine IP-Adresse in Server-Logs, um die Seite auszuliefern und abzusichern. Wir haben keinen Zugriff auf diese Logs. Die Seite setzt keine Cookies, nutzt kein Tracking und keine Analyse und lädt keine externen Schriften oder Skripte. Rechtsgrundlage: Art. 6 Abs. 1 lit. f DSGVO. Siehe die [GitHub-Datenschutzerklärung](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement). **[pro]** Formulierung zur Übermittlung in die USA prüfen (GitHub ist nach dem EU-US Data Privacy Framework zertifiziert — verifizieren).

## 9. Speicherdauer

- **In der App:** bis du sie löschst. Ein gelöschtes Training ist entfernt. **Deinstallieren oder *Einstellungen → Apps → ZnyprFit → Speicher → Daten löschen*** entfernt alle App-Daten von deinem Handy.
- **Automatische Sicherung:** gesteuert von Google und deinen Kontoeinstellungen. Du kannst sie in den Sicherungseinstellungen deines Google-Kontos löschen.
- **Exportierte Dateien:** bis du sie löschst.
- **E-Mails:** siehe Abschnitt 6.

## 10. Deine Rechte

Nach der DSGVO hast du das Recht auf Auskunft, Berichtigung, Löschung, Einschränkung der Verarbeitung, Datenübertragbarkeit und Widerspruch (Art. 15–21 DSGVO). Für die Daten in der App kannst du das alles selbst tun: Trainings ansehen, bearbeiten, löschen und als CSV oder Backup-Datei exportieren. Für E-Mails, die du uns geschickt hast, schreib uns an die oben genannte Adresse.

Du hast außerdem das Recht, dich bei einer Datenschutz-Aufsichtsbehörde zu beschweren, z. B. in deinem Land oder in dem Bundesland, in dem der Entwickler wohnt. **[pro]** Zuständige Behörde nennen, sobald die Adresse feststeht.

## 11. Kinder

ZnyprFit richtet sich an Erwachsene (ab 18). Die App ist nicht für Kinder gemacht, und wir erhalten wissentlich keine Daten von Kindern.

## 12. Keine medizinische Beratung

ZnyprFit ist ein Trainingstagebuch. Es diagnostiziert, behandelt oder verhindert keine Verletzungen oder Krankheiten und ist kein Medizinprodukt.

## 13. Änderungen

Sollte die App jemals Daten irgendwohin senden (z. B. freiwillige Absturzberichte oder Synchronisation), aktualisieren wir diese Erklärung **bevor** die Version erscheint, holen wo nötig deine Einwilligung ein und passen die Angaben zur Datensicherheit bei Google Play an. Das Datum oben zeigt die aktuelle Fassung.

## 14. Kontakt

Fragen zum Datenschutz: [znyprfitness@gmail.com](mailto:znyprfitness@gmail.com)

English version: [Privacy Policy](PRIVACY_POLICY.md).
