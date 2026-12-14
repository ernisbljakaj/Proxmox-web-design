# VirtuDesk auf dem Schulserver

Das Archiv `virtudesk-schule.zip` enthält den gebauten Browser-Client, die frisch aus Backend-Commit `04fd415` gebaute Java-Anwendung, das Referenzschema, die Apache-Vorlage und diese Anleitung. Die beiden vorgeschlagenen Backend-Patches sind separate Freigabeunterlagen. Die JAR entspricht dem Originalstand. Im vollständigen Testlauf bestehen 36 von 38 Tests. Neben dem unten beschriebenen Sitzungsablauf scheitert ein Test für eine nicht erreichbare DB bereits beim Aufbau seines Hikari-Testpools.

## Ports und Voraussetzungen

| Verbindung | Adresse auf dem Schulserver |
|---|---|
| Browser → Apache, UI, REST und WS | `http://10.5.60.104:8080/` |
| Apache → Java, REST und WS | `127.0.0.1:8081` |
| Java → Proxmox | Vorhandener Proxmox-Host, gewöhnlich HTTPS/WSS auf 8006 |
| Java → MariaDB | Vorhandene Schuldatenbank, gewöhnlich Port 3306 |

Die Vorlage setzt Apache und Java auf derselben Maschine voraus. Apache 2.4.47+ übernimmt das WebSocket-Upgrade mit `mod_proxy_http`. Java registriert keine statischen Dateien. Zugangsdaten gehören ausschliesslich in die serverseitige Konfiguration. Java 25, eine mit dem vorhandenen Passwort-Hash kompatible Linux-libcrypt und eine erreichbare MariaDB sind erforderlich. Auf dem Zielserver genügen die gebauten Dateien.

## Dateien installieren (Debian/Ubuntu, nach Freigabe)

1. ZIP in ein neues Verzeichnis entpacken. Vorhandene JAR, Webroot, Apache-Konfiguration und lokale Backend-Konfiguration für einen Rollback sichern. Den bisherigen Dienst auf Port 8080 vor der Portumstellung kontrolliert beenden. Den Dienstnamen der bestehenden Installation verwenden.
2. `backend/proxmox-manager-backend.jar` nach `/opt/virtudesk/proxmox-manager-backend.jar` kopieren. `dist/index.html` und den kompletten Ordner `dist/assets/` zusammen unter `/var/www/virtudesk/` bereitstellen. Die Startdatei liegt dann direkt in `/var/www/virtudesk/index.html`. Das dynamisch geladene Asset `rfb-*.js` wird beim Öffnen der Konsole benötigt.
3. Im Arbeitsverzeichnis `/opt/virtudesk/` die vorhandene Java-`.env` mit den DB- und Proxmox-Werten des Servers bereitstellen. Leserechte auf das Dienstkonto beschränken. Alternativ dieselben Schlüssel über die Dienstumgebung setzen. Folgende Werte im aktiven Konfigurationsmedium setzen:

   ```dotenv
   APP_HOST=127.0.0.1
   APP_PORT=8081
   ```

   Die weiteren Schlüssel sind `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `PROXMOX_HOST`, `PROXMOX_PORT`, `PROXMOX_SCHEME` und optional `SESSION_TIMEOUT_MINUTES` (Standard 60). Die Browser-Adresse hat keinen Einfluss auf `PROXMOX_SCHEME`. Für eine bestehende DB die Tabellen `users`, `proxmox_tokens` und `sessions` mit `backend/schema.sql` vergleichen. Das Schema ist für eine Neuinstallation beigefügt. Jedem freigegebenen VirtuDesk-Benutzer muss bereits ein eigener Proxmox-Token zugeordnet sein.
4. Java als Dienstkonto aus dem Verzeichnis der `.env` starten. Für einen bestehenden Dienst dieselben Werte als Arbeitsverzeichnis und Startkommando übernehmen.

   ```sh
   cd /opt/virtudesk
   java -jar proxmox-manager-backend.jar
   ```

5. `apache/virtudesk.conf.template` als `/etc/apache2/sites-available/virtudesk.conf` ablegen. In `/etc/apache2/ports.conf` einmal `Listen 8080` konfigurieren. Vorhandene Listen-Direktiven und andere VirtualHosts auf diesem Port prüfen. Module und Site aktivieren:

   ```sh
   sudo a2enmod proxy proxy_http headers rewrite
   sudo a2ensite virtudesk.conf
   sudo apache2ctl configtest && sudo systemctl reload apache2
   ```

6. `http://10.5.60.104:8080/` im Browser öffnen. `GET /api/auth/me` liefert vor der Anmeldung 401, nach Anmeldung 200. Beim Öffnen einer bereits laufenden VM folgen ein Ticket-POST und ein WS-Upgrade. In Firefox unter Netzwerk zuerst HTTP-Status, dann Close-Code und Zeitpunkt prüfen. Ein 101 bestätigt den ersten Hop. Der erste binäre RFB-Gruss bestätigt zusätzlich den Datenfluss vom Upstream. Das mitgelieferte Access-Log-Format hält die Query aus dem Log. Für Rückmeldungen genügen Zeit, Pfad ohne Query, Status und Close-Code.

## Sitzungsablauf und HTTP

Für die unveränderte JAR müssen JVM-Zeitzone und MariaDB-Verbindungszeitzone übereinstimmen. Der JDBC-Treiber übermittelt den Ablaufzeitpunkt als lokale Zeit, die Datenbank vergleicht ihn mit `NOW()`. Bei UTC-Datenbanksitzungen Java beispielsweise mit `java -Duser.timezone=UTC -jar proxmox-manager-backend.jar` starten. Eine bestehende Schul-Datenbank kann anders konfiguriert sein. Der separat getestete Patch speichert und liest den Zeitpunkt als Unix-Zeit.

HTTP überträgt Passwort, Cookie, Konsolenticket und Bildschirminhalt unverschlüsselt. Firefox meldet deshalb das Passwortfeld. noVNC 1.7 prüft `window.isSecureContext` und meldet die LAN-HTTP-Origin. Klassische VNC-Passwortauthentifizierung verwendet die mitgelieferte DES-Implementierung. Andere Verfahren, etwa RSA-AES mit `crypto.subtle`, benötigen einen sicheren Kontext. Im lokalen Firefox-Test mit unsicherer HTTP-Origin, Apache, der unveränderten Java-Integration und einer simulierten QEMU-Konsole gelangen Passwortprüfung, RFB-Verbindung und reguläres Schliessen. Die Browsermeldungen bleiben sichtbar. Der geteilte Java-HTTP-Client verwendet für REST und WebSocket einen TrustManager, der Proxmox-Zertifikatsketten akzeptiert, unabhängig von der gegenteiligen Angabe im Backend-README.

## Tests wiederholen und zurückrollen

Im Repository auf `integration` laufen `npm ci`, `npm test`, `npm run lint`, `npx tsc --noEmit` und `npm run build`. Java benötigt JDK 25 und Maven 3.9+. `mvn -f backend/pom.xml package` führt die Backend-Suite aus. Für die vier MariaDB-Tests braucht Testcontainers eine erreichbare Docker-kompatible Laufzeit. `integration-tests/run-console-test.sh` führt den zusätzlichen Transporttest in einer temporären Quellkopie aus.

Zum Zurückrollen den neuen Java-Prozess kontrolliert beenden, gesicherte JAR, Bind-Adresse, Port, Webroot und VirtualHost gemeinsam wiederherstellen, Apache-Konfiguration prüfen und die bisherigen Dienste starten.
