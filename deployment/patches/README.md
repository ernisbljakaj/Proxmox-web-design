# Übergabe an das Backend-Team

Bezug ist der Backend-Commit `04fd41519d6f3b607e093c97a84a2567ca71cb63`. Beide Vorschläge liegen separat zur Prüfung vor. Das Schul-Paket verwendet die Original-JAR dieses Stands.

### 1. Schreibvorgänge im VNC-Proxy

**Betroffene Datei:** `backend/src/main/java/com/proxmox/manager/websocket/VncWebSocketProxy.java`.

Der Proxy stellt Schreibaufträge an Jetty in eine Warteschlange. Jetty schreibt asynchron. Ist der Browser langsam, kann der nächste Auftrag beginnen, während der vorherige noch aussteht. Der Patch fordert die nächste Proxmox-Nachricht erst an, wenn Jetty die vorherige vollständig geschrieben hat. Ein Schreibfehler beendet die Verbindung mit Code 1011. In Gegenrichtung wartet der Proxy ebenfalls auf den Abschluss jedes Sendevorgangs. [Patch ansehen](console-flow-control.patch)

**Testbefund:** Der binäre WebSocket-Rundlauf gelang mit beiden Varianten. Mit dem Original gelangen in Firefox über HTTP auch die klassische VNC-Passwortprüfung und das reguläre Schliessen über Apache gegen eine simulierte Proxmox-Konsole. Ob die Schreibvorgänge den gemeldeten Abbruch auf dem Schulserver verursacht haben, ist offen.

### 2. Sitzungsablauf und Test für einen Datenbankausfall

**Betroffene Dateien:** `backend/src/main/java/com/proxmox/manager/repository/SessionRepository.java` und `backend/src/test/java/com/proxmox/manager/DatabaseIntegrationTest.java`.

Im MariaDB-Test blieb eine abgelaufene Session bei unterschiedlichen JVM- und Datenbank-Zeitzonen gültig. Der Patch übergibt den Ablaufzeitpunkt als Unix-Sekunden an MariaDB und liest ihn in derselben Form zurück. Das Tabellenschema bleibt verwendbar. Im Ausfalltest verhinderte bereits die Initialisierung des Hikari-Testpools den Aufruf des Repositorys. Der geänderte Test lässt den Pool starten und prüft den Verbindungsfehler beim vorgesehenen Aufruf. [Patch ansehen](session-expiry-and-db-test.patch)

**Testbefund:** Mit MariaDB 11.4 bestanden im Original 36 von 38 Tests. Die beiden Fehlschläge betrafen die oben beschriebenen Fälle. In einer temporären Kopie mit beiden Patches bestanden alle 38 Backend-Tests und der zusätzliche WebSocket-Transporttest.

### Betrieb mit der Original-JAR

Das vorhandene ZIP kann direkt nach der beiliegenden Anleitung installiert werden. JVM und MariaDB-Sitzung müssen für den korrekten Sitzungsablauf dieselbe Zeitzone verwenden. Bei einer UTC-Datenbanksitzung lautet der Startbefehl im Verzeichnis der Backend-Konfiguration `java -Duser.timezone=UTC -jar proxmox-manager-backend.jar`. [Deployment-Anleitung](../DEPLOYMENT.md)
