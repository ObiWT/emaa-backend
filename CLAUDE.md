# EMAA – backend

REST API na evidenciu žiakov, dochádzky a platieb pre školy bojových umení (Wing Tsun, WT Kids, Chanbara, Escrima, Chi-Kung). Každé používateľské konto patrí jednej škole.

Frontend je samostatný repozitár `emaa-frontend` (Angular). Zmena endpointu alebo DTO sa musí premietnuť aj tam (`src/app/models`, `src/app/services`).

## Komunikácia
- Po slovensky, stručne, s priamo použiteľným kódom.
- Pri neistote o fakte alebo API to povedz, nevymýšľaj.

## Stack
Java 21, Spring Boot 3.4.4 (WAR), Maven, jOOQ, PostgreSQL 16, Flyway, Spring Security + JWT (jjwt 0.11.5), Lombok. Žiadne JPA/Hibernate.

## Príkazy
Maven wrapper v projekte nie je, používa sa nainštalovaný `mvn`.

```
docker compose up -d                      # lokálna PostgreSQL na porte 5432
mvn spring-boot:run                       # štart na http://localhost:8080
mvn clean package                         # build WAR
mvn generate-sources -DgenerateJooq=true  # pregenerovanie jOOQ tried z databázy
```

Premenné prostredia: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (Base64, min. 256 bitov), voliteľne `JWT_EXPIRATION` (ms, predvolene 2 h) a `PORT`.

**Štart aplikácie automaticky spustí Flyway migrácie na databáze z `DB_URL`.** Pred spustením over, že to nie je produkčná databáza.

Automatické testy zatiaľ neexistujú; `PasswordHashGeneratorTest` je len pomocný generátor hashu.

## Štruktúra (`src/main/java/sk/emaa`)
- `controller` – REST endpointy pod `/api`
- `service` – biznis logika a jOOQ dotazy cez `DSLContext` (samostatná repository vrstva nie je)
- `dto` – Java `record`y
- `security`, `config` – JWT filter, `SecurityConfig`, CORS
- `util/AppConstants` – typy platieb a programov
- `model/entity` – **generované jOOQ triedy, needituj ručne**

## Zmeny databázy
1. Pridaj nový skript `src/main/resources/db/migration/V<n>__<popis>.sql`. Existujúce migrácie nikdy neupravuj.
2. Spusti migráciu na vývojovej databáze.
3. Pregeneruj jOOQ triedy a commitni ich spolu so skriptom. Docker build ich negeneruje.

Všetko v databáze je po anglicky (tabuľky, stĺpce, kódy, uložené texty), preklady patria do frontendu.

Každá organizácia (EMAA, v budúcnosti možno EMAS) má vlastnú databázu. Jej údaje, napríklad zoznam umení, patria do `db/seed/<organizácia>.sql`, nie do migrácií.

`schema.sql` je neaktuálny a pri štarte sa nespúšťa (`spring.sql.init.mode=never`), zdrojom pravdy sú migrácie.

Pozor: `baseline-on-migrate=true` a `baseline-version=1` znamenajú, že na neprázdnej databáze bez Flyway histórie sa V1 preskočí.

## Doménový model
- `school` – škola; ceny tu už nie sú
- `user_account`, `role`, `user_role` – prihlásenie a roly (`ADMIN`, `APP_INSTRUCTOR`, `APP_STUDENT`), jeden používateľ ich môže mať viac
- `student` – osobné údaje, strava, `active`, `student_type` (`STUDENT` / `INSTRUCTOR`)
- `martial_art` – zoznam umení spoločný pre všetky školy v databáze: `code` (jedinečný), `name`, `program_type` (`CONTINUOUS` / `COURSE`), `color`
- `school_martial_art` – čo škola ponúka: `active` a predvolené ceny
- `student_martial_art` – priradenie žiaka k umeniu: `active`, `grade`, `payment_type` (`MONTHLY` / `YEARLY` / `CREDIT` / `NO_PAYMENT`), `base_payment_amount`, `credit`
- `training`, `attendance` – tréning jedného umenia a prítomnosť žiakov
- `credit_transaction` – všetky platby a pohyby kreditu: `transaction_type` (`PAYMENT` / `TOP_UP` / `DEDUCTION` / `REFUND`), `period_month`, `period_year`

**Kľúčové rozhodnutie:** spôsob platby, stupeň aj kredit sú per bojové umenie, preto patria do `student_martial_art`, nie do `student`.

## Biznis pravidlá
- `addTraining` založí dochádzku (`present = false`) len aktívnym žiakom s aktívnym priradením k danému umeniu. Neskôr priradení žiaci sa spätne nedopĺňajú.
- Dochádzka mesiaca ukazuje aktívnych žiakov a k nim dnes neaktívnych, ak boli v tom mesiaci aspoň raz prítomní.
- Pri type `CREDIT` prítomnosť odpočíta 1 vstup; jej zrušenie alebo zmazanie tréningu ho vráti.
- `credit` je počet vstupov, `credit_transaction.amount` je suma v eurách.
- Mesačná platba má `period_month` aj `period_year`, ročná len `period_year`, kreditné pohyby ani jedno (stráži to CHECK v databáze).
- `PUT /api/student` pri existujúcom priradení nemení `credit` (na to je `add-credit`) a nezmaže priradenia chýbajúce v zozname; na odobratie pošli `active: false`.
- Dátum narodenia chodí v DTO ako `dd.MM.yyyy`, dátum tréningu ako ISO.

## Bezpečnosť
- Token obsahuje `roles` (zoznam), `schoolId` a `schoolName`. Každá nová metóda služby musí cez `SchoolAccess` overiť, že údaje patria škole prihláseného používateľa. Na cudzie údaje sa odpovedá 404.
- 401 = problém s prihlásením (frontend používateľa odhlási), 403 = chýba rola (frontend len zobrazí hlášku).
- Roly (kódy v `security/Roles`): `APP_INSTRUCTOR` spravuje celú svoju školu vrátane cenníka, ponuky umení a adresy, nemení len `grade`. `ADMIN` je pre celú organizáciu a smie všetko, ako jediný mení `grade`, školu mať nemusí.
- Keď žiaka uloží inštruktor, ostane pôvodný `grade`, pri novom priradení je 0.
- Admin posiela školu, v ktorej pracuje, v hlavičke `X-School-Id`; pri ostatných rolách sa ignoruje. Údaje naprieč školami (`GET /api/schools`, `GET /api/students`) sú len pre admina.
- Prihlási sa len aktívne konto s rolou `ADMIN` alebo `APP_INSTRUCTOR`. Žiaci (`APP_STUDENT`) prístup zatiaľ nemajú, neskôr ho možno dostanú.
- Roly sa priraďujú priamo v databáze, GUI na to nie je. Zmena platí po novom prihlásení.
- Heslá, tokeny ani osobné údaje žiakov nepatria do gitu ani do logov.
