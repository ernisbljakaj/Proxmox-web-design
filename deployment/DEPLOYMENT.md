# VirtuDesk auf Apache bereitstellen

Dieses Paket enthält `dist/` (fertige Browser-Dateien), `apache/virtudesk.conf.template` und diese Anleitung. Auf dem Apache-Server sind **weder Node.js noch npm** nötig. Die Dateien wurden lokal gebaut. Die Browser-Anwendung verwendet dieselbe HTTP-Origin für `/api` und den noVNC-WebSocket; sie verbindet sich nicht direkt mit `10.5.60.104:8080`.

## Voraussetzungen

- Apache HTTP Server **2.4.47 oder neuer** mit `mod_proxy`, `mod_proxy_http`, `mod_headers` und `mod_rewrite`. `mod_proxy_http` übernimmt auch das WebSocket-Upgrade. Auf Debian/Ubuntu: `sudo a2enmod proxy proxy_http headers rewrite`.
- Die [Apache-Dokumentation zum Proxy-Upgrade](https://httpd.apache.org/docs/2.4/mod/mod_proxy.html#protocol-upgrade) beschreibt `upgrade=websocket`.
- Der Hostname in `ServerName` muss zum Testserver passen. Ein SSL-Zertifikat ist für diese HTTP-Konfiguration nicht erforderlich.
- Apache muss `10.5.60.104:8080` erreichen können. Browser- und Backend-Verbindungen laufen unverschlüsselt; Zugriff auf das geschützte Testnetz begrenzen.
- Das Java-Backend, seine Datenbank und die Proxmox-Zuordnung müssen separat betriebsbereit sein. Diese Anleitung verändert sie nicht.

## Installation

1. ZIP auf den Apache-Server übertragen und entpacken: `unzip virtudesk-apache.zip -d /tmp/virtudesk-release`.
2. Dateien aus `dist/` nach `/var/www/virtudesk/` kopieren. Dort muss **`index.html` direkt liegen**, nicht noch einmal in einem Unterordner `dist`.
3. `apache/virtudesk.conf.template` als Vorlage für einen lokalen VirtualHost verwenden. `ServerName` und gegebenenfalls `${APACHE_LOG_DIR}` an die Apache-Installation anpassen. `DocumentRoot` ist `/var/www/virtudesk/`; der Backend-Proxy zeigt bereits auf `http://10.5.60.104:8080/api/`.
4. Benötigte Module aktivieren und die Site in Apache einbinden. Unter Debian/Ubuntu liegt die bearbeitete Konfiguration typischerweise unter `/etc/apache2/sites-available/`; danach `sudo a2ensite <dateiname>.conf`.
5. Mit `sudo apache2ctl configtest` die Konfiguration prüfen und Apache erst nach erfolgreichem Test mit `sudo systemctl reload apache2` neu laden. Auf anderen Distributionen heißen die Befehle gegebenenfalls `httpd -t` und `systemctl reload httpd`.

## Funktionsprüfung nach der Bereitstellung

1. `http://<Test-Host>/` lädt die Login-Seite ohne Demo-Badge auf Port 80.
2. Ohne Anmeldung muss `http://<Test-Host>/api/auth/me` eine **401-JSON-Antwort** liefern, keine `index.html`.
3. Mit einem freigegebenen Testkonto anmelden. In den Browser-Entwicklertools prüfen, dass `PM_SESSION` als `HttpOnly` und `SameSite=Lax` erscheint. Apache verändert das Cookie nicht und fügt kein `Secure` hinzu. Keine Cookie-Werte in Tickets oder Screenshots teilen.
4. Die VM-Liste laden. Für eine laufende Test-VM die Konsole öffnen: Der WebSocket muss unter `ws://<Test-Host>/api/proxmox/vms/.../console/ws` erfolgreich upgraden. Die Ticket-URL nicht in Logs oder Screenshots kopieren.
5. Mit einem ausdrücklich freigegebenen Testkonto die sichtbaren Start-, Shutdown- und Reboot-Aktionen prüfen. Das Frontend zeigt vorher einen Bestätigungsdialog und aktualisiert die VM-Liste nach Task-Ende. Ohne passende Proxmox-Tokenrechte muss der Backend-Aufruf mit 403 scheitern.
6. Einen unbekannten Frontend-Pfad aufrufen: Die Anwendung sollte `index.html` erhalten. Ein unbekannter `/api/...`-Pfad muss dagegen eine Backend-Antwort oder einen API-Fehler liefern.

## Hinweise

- **Nur für die geschützte Testumgebung:** Über HTTP sind Login-Passwort und Session-Cookie auf dem Transportweg nicht verschlüsselt. Den Testserver nicht öffentlich zugänglich machen und keine produktiven Zugangsdaten verwenden.
- Die Oberfläche bietet Start, Shutdown und Reboot. Das Backend prüft die Session und verwendet den Proxmox-Token des Benutzers; es hat keine gesonderte Rollenfreigabe für VM-Aktionen. Die Proxmox-Tokenrechte müssen Schreibzugriffe einschränken. Weitere Verwaltungsrouten des Backends sind ebenfalls über Tokenrechte zu begrenzen.
- Der kopierte Backend-Stand verwendet einen TLS-Kontext ohne Zertifikatsprüfung für die Proxmox-REST-Verbindung. Das ist ein offener Sicherheitsaspekt für den Backend-Eigentümer, keine Apache-Einstellung.
- Das Access-Log der Vorlage protokolliert bewusst keine Query-Parameter, weil die noVNC-WebSocket-Adresse ein kurzlebiges Ticket enthält. Dieses Logformat bei Anpassungen beibehalten.
- Der Produktions-Build deaktiviert Demo-Daten auch dann, wenn beim Bauen `VITE_DEMO_MODE=true` gesetzt wäre. Backend-Ausfälle werden als Fehler angezeigt.
- Das Vite-Proxy-Setup gilt nur für lokale Entwicklung; Apache übernimmt im Betrieb den Reverse Proxy für HTTP und WebSocket.
