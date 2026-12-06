# Kurzovní lístky

Ukázková fullstack aplikace pro načítání kurzů ze sandboxu České spořitelny, jejich uložení do PostgreSQL a zobrazení seznamu a detailu měny. Backend používá JDK 25, Spring Boot a Spring Data JPA. Frontend tvoří HTML, CSS a JavaScript a je součástí stejného Spring Boot JAR.

## Požadavky

- JDK 25 a správně nastavené `JAVA_HOME`.
- Docker s Docker Compose pro lokální PostgreSQL.
- Node.js 22 pro frontendové testy; pro spuštění aplikace není potřeba.
- Připojení k internetu pro první stažení Mavenu a závislostí, Docker image a načítání dat banky.

Pro sestavení i spuštění používejte JDK 25. Stejná verze je nastavená v `pom.xml`, v IntelliJ IDEA i v CI.

Maven se spouští přiloženým wrapperem, není nutné ho instalovat samostatně. Příkazy spouštějte z kořene repozitáře.

## Spuštění

```bash
git clone https://github.com/Standik24/1.PF.git
cd 1.PF
docker compose up -d --build --wait
```

Compose spustí pouze databázi. PostgreSQL je dostupný na `localhost:5432`, databáze se jmenuje `exchange_rates`, uživatel je `exchange_app` a lokální heslo `local_exchange`. Porty 5432 a 8080 musí být volné. Databázové tabulky vytvoří Hibernate při startu aplikace.

Spusťte backend a web:

```bash
# Linux / macOS / Git Bash
bash ./mvnw spring-boot:run
```

```powershell
# Windows PowerShell
.\mvnw.cmd spring-boot:run
```

Po startu otevřete [http://localhost:8080](http://localhost:8080). HTML neotevírejte přímo ze souboru: web používá API poskytované spuštěným backendem.

## První načtení dat

Nová databáze je prázdná. Web načítá pouze uložené kurzy (`usedb=true`), proto je nejprve potřeba provést import z banky.

Ve druhém terminálu spusťte:

```bash
curl --fail "http://localhost:8080/api/v1/exchange-rates?usedb=false"
```

Ve Windows PowerShell použijte:

```powershell
Invoke-RestMethod 'http://localhost:8080/api/v1/exchange-rates?usedb=false'
```

Stejnou adresu lze otevřít i v prohlížeči. Po úspěšném importu obnovte stránku aplikace. Odkaz „Zobrazit“ otevře detail konkrétního záznamu.

Pro ruční ověření lze importovat [Postman kolekci](docs/exchange-rates.postman_collection.json) a postupně spustit požadavek „Načíst z banky a uložit“ a „Přečíst uložené kurzy z databáze“. Kolekce ověřuje, že databáze obsahuje právě uložené záznamy.

## REST API

| Požadavek | Chování |
| --- | --- |
| `GET /api/v1/exchange-rates?usedb=true` | Vrátí všechny uložené záznamy z databáze, bez volání banky. Prázdná databáze vrátí `[]`. |
| `GET /api/v1/exchange-rates?usedb=false` | Získá seznam ze sandboxu banky, uloží jej a vrátí uložené záznamy s databázovým ID. |

Parametr `usedb` je povinný; používejte `true` nebo `false`. Odpověď je JSON pole. Sandbox poskytuje demonstrační data.

Import ukládá pouze nové záznamy. Duplicita znamená shodu všech hodnot z banky kromě databázového ID; rozdílný počet koncových nul u desetinných čísel nehraje roli. Opakovaný import stejných dat vrátí existující záznamy se stejnými ID. Změněný kurz, datum platnosti nebo jiná hodnota vytvoří nový záznam. Duplicity uvnitř jedné odpovědi banky se také sloučí.

Import běží v transakci s PostgreSQL zámkem tabulky, takže souběžné importy této aplikace nevloží stejné řádky. Běžné čtení zůstává dostupné. Existující duplicity z dřívějších importů se automaticky nemažou; při shodě se vrací nejstarší záznam podle ID. Web nadále zobrazuje všechny uložené řádky.

## Konfigurace

Výchozí nastavení je v [application.properties](src/main/resources/application.properties). Proměnné prostředí nastavte před spuštěním aplikace:

| Proměnná | Výchozí hodnota / význam |
| --- | --- |
| `CSAS_API_KEY` | Sandboxový klíč ze zadání. |
| `CSAS_CONNECT_TIMEOUT_MS` | `3000` – timeout připojení k bance v ms. |
| `CSAS_READ_TIMEOUT_MS` | `10000` – timeout čtení odpovědi banky v ms. |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/exchange_rates` |
| `SPRING_DATASOURCE_USERNAME` | `exchange_app` |
| `SPRING_DATASOURCE_PASSWORD` | `local_exchange` |

Oba timeouty musí být kladné. Při změně databázových přístupů musí nastavení aplikace odpovídat databázi.

## Testy a sestavení

Backendové testy a vytvoření spustitelného JAR:

```bash
bash ./mvnw -B -ntp verify
```

Ve Windows PowerShell:

```powershell
.\mvnw.cmd -B -ntp verify
```

Frontendové testy spusťte samostatně, Maven je nespouští:

```bash
node --test src/test/frontend/app.test.cjs
```

Frontend nemá npm závislosti ani samostatný build. Statické soubory Maven automaticky přibalí do JAR. Jednotkové backendové testy nahrazují databázové repository a odpovědi banky testovacími objekty; nepotřebují běžící PostgreSQL ani skutečné bankovní API. Frontendové testy používají jednoduchou náhradu DOM, ne skutečný prohlížeč. Jednotkové testy neověřují reálné databázové ukládání ani vzhled stránek.

Databázové integrační testy ověřují prázdnou databázi, opakovaný import, zachování ID a dva souběžné importy proti skutečnému PostgreSQL. V CI běží automaticky. Lokálně jsou zapnuté pouze při `RUN_DATABASE_TESTS=true`. Vyžadují **samostatnou testovací databázi** `exchange_rates_test` na portu 55432 s uživatelem a heslem `exchange_test`; adresu lze změnit přes `TEST_DATABASE_URL`. Testy používají `create-drop` a mažou testovací tabulky, proto je nikdy nesměrujte na databázi aplikace. Bankovní API je i v těchto testech nahrazené testovací odpovědí.

Výsledný balíček spusťte při běžící databázi:

```bash
java -jar target/1_PF-0.0.1-SNAPSHOT.jar
```

Před spuštěním JAR ukončete případnou aplikaci spuštěnou přes `spring-boot:run`, aby nebyl obsazen port 8080.

## CI

[GitHub Actions workflow](.github/workflows/ci.yml) se spouští při každém pull requestu, při pushi do `main` a ručně přes `workflow_dispatch`.

Na Ubuntu nastaví JDK 25 a Node.js 22, spustí oddělenou testovací PostgreSQL databázi, frontendové testy a potom Maven `verify` pro jednotkové i databázové integrační testy a sestavení. Při úspěchu uloží JAR jako artefakt `exchange-rates-jar`. Backendové testovací reporty uloží jako `backend-test-reports`, pokud vznikly, i při chybě testů. Artefakty se uchovávají 7 dní a jsou dostupné v detailu běhu na kartě **Actions**.

Workflow se aktivuje po commitnutí a odeslání na GitHub. Automatické nasazování není součástí projektu. Podkladem konfigurace je [dokumentace GitHub Actions pro Maven](https://docs.github.com/en/actions/tutorials/build-and-test-code/java-with-maven) a [Node.js](https://docs.github.com/en/actions/tutorials/build-and-test-code/nodejs).

## Ukončení

Aplikaci ukončete pomocí `Ctrl+C`. Databázi zastavte příkazem:

```bash
docker compose down
```

Uložené kurzy zůstávají v pojmenovaném Docker volume a budou dostupné při příštím spuštění.
