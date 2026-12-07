# TP5 Spring Cloud

TP5 Spring Cloud : Configuration centralisée de la « Calculatrice » avec Spring Cloud Config, Eureka, Gateway et OpenFeign

## Compte-Rendu : TP5 - Configuration centralisée avec Spring Cloud Config

### Contexte Universitaire

- Établissement : Faculté des Sciences de Sfax (FSS)
- Matière : Architecture MicroServices
- Filière : Master Professionnel (MPSRCC1)
- Année Universitaire : 2026-2027
- Enseignantes : Corinne Amel ZAYANI, Amal ABID
- Étudiant : **Nour Elhak Ben Mefteh**

### Environnement

- JDK 21+
- Maven (intégré à IntelliJ)
- Spring Boot 4.0.9 et Spring Cloud 2025.1.x
- IntelliJ IDEA
- Git (dépôt de configuration lu par le serveur via JGit)
- Swagger UI (springdoc-openapi 3.x) et Lombok

---

## 1. Présentation et objectifs

Au TP4, chaque microservice possédait son propre `application.properties` embarqué dans son `.jar`. Cette organisation avait trois faiblesses :

1. Les mêmes réglages (`eureka.instance.*`, `registry-fetch-interval-seconds`, `loadbalancer.cache.ttl`, `forward-headers-strategy`) étaient recopiés dans plusieurs fichiers.
2. Changer une valeur obligeait à recompiler, redéployer et redémarrer chaque instance.
3. Aucune distinction entre environnements (dev / prod) et aucun historique des modifications.

Dans ce TP, ces trois problèmes sont résolus avec **Spring Cloud Config** :

- un **dépôt Git** `calculatrice-config-repo` contient tous les fichiers de propriétés ;
- un nouveau microservice **`config-service`** (port 9999, annotation `@EnableConfigServer`) lit ce dépôt et le sert par une API REST `GET /{service}/{profil}` ;
- `calcul-service` et `historique-service` deviennent **clients** du serveur (`spring-cloud-starter-config` + `spring.config.import=optional:configserver:http://localhost:9999`) ;
- les **profils** `dev` et `prod` permettent de recevoir une configuration différente selon l'environnement ;
- `POST /actuator/refresh` recharge la configuration **sans redémarrer** le microservice.

## 2. Architecture

| Programme | Port | Rôle |
|---|---|---|
| eureka-service | 8761 | Annuaire des services (TP4, inchangé) |
| **config-service** | **9999** | **Nouveau : serveur de configuration, lit le dépôt Git** |
| calcul-service (instance 1) | 8081 | Client de configuration, profil `dev` (partie F) |
| calcul-service (instance 2) | 8083 | Client de configuration, profil `prod` (partie F) |
| historique-service | 8082 | Client de configuration, lu avec `@ConfigurationProperties` |
| gateway-service | 8888 | Passerelle (TP4, inchangée) |

**Ordre de lancement :** `eureka-service` → `config-service` → `calcul-service` → `historique-service` → `gateway-service`.

### Structure du dépôt

```
calculatrice-spring-cloud
├── pom.xml                       (pom parent : regroupe les 5 modules)
├── eureka-service                (8761)
├── config-service                (9999)  nouveau
├── calcul-service                (8081 / 8083)
├── historique-service            (8082)
├── gateway-service               (8888)
└── calculatrice-config-repo.zip  (dépôt Git de configuration, avec .git)
```

### Contenu du dépôt de configuration `calculatrice-config-repo`

| Fichier | Propriétés principales |
|---|---|
| `application.properties` | Réglages communs à tous les services : `eureka.instance.*`, `prefer-ip-address=true`, `lease-renewal-interval-in-seconds=5`, `lease-expiration-duration-in-seconds=10`, `registry-fetch-interval-seconds=5`, `loadbalancer.cache.ttl=5s`, `forward-headers-strategy=framework`, `calculatrice.equipe` |
| `calcul-service.properties` | `calcul.max-operande`, `calcul.message` (tout profil) |
| `calcul-service-dev.properties` | `calcul.max-operande=100` |
| `calcul-service-prod.properties` | `calcul.max-operande=1000000` |
| `historique-service.properties` | `historique.max-operations`, `historique.message` (tout profil) |
| `historique-service-dev.properties` | `historique.max-operations=3` |
| `historique-service-prod.properties` | `historique.max-operations=1000` |

### Ordre de priorité des sources de configuration

| Priorité | Source |
|---|---|
| 1 (la plus forte) | Ligne de commande (`--server.port=8083 --spring.profiles.active=dev`) |
| 2 | Dépôt Git : `{service}-{profil}.properties` |
| 3 | Dépôt Git : `{service}.properties` |
| 4 | Dépôt Git : `application.properties` (commun) |
| 5 | `application.properties` local du module (dans le `.jar`) |
| 6 (la plus faible) | Valeurs par défaut de Spring Boot / Spring Cloud |

Trois propriétés restent obligatoirement dans le fichier local : `spring.application.name` (le nom envoyé au serveur), `spring.config.import` (l'adresse du serveur) et `server.port`.

---

## 3. Réalisation et tests

> **Légende des cadres de ce document :**  
> 📸 = capture **déjà fournie**, l'image est placée juste sous le cadre.  
> 🕓 = capture **à ajouter** : faire la capture, la copier dans `docs/images/` avec le nom indiqué, puis coller la ligne indiquée.

### 3.1 Tableau de bord Eureka : les services sont enregistrés

Adresse : `http://localhost:8761`

<img width="958" height="1078" alt="Capture d&#39;écran 2026-11-24 145004" src="https://github.com/user-attachments/assets/09fa7d02-80fe-416e-aa82-aca02f1b54e7" />


**Description :** la rubrique *Instances currently registered with Eureka* affiche quatre applications, toutes en statut **UP (1)** :

| Application | Instance enregistrée |
|---|---|
| CALCUL-SERVICE | `calcul-service:8083` |
| CONFIG-SERVICE | `config-service:9999` |
| GATEWAY-SERVICE | `gateway-service:8888` |
| HISTORIQUE-SERVICE | `historique-service:8082` |

**Ce que cette capture prouve :**
- `config-service` est bien un client Eureka : il apparaît dans l'annuaire sous le nom `CONFIG-SERVICE` (étape C.5).
- Les identifiants des instances ont la forme `nom:port`. Cette forme vient de la ligne `eureka.instance.instance-id=${spring.application.name}:${server.port}` du fichier **`application.properties` du dépôt Git**, et non plus du fichier local du microservice : chaque service substitue les `${...}` avec ses propres valeurs.
- `registered-replicas` vaut `http://localhost:8761/eureka/` et le message rouge *Self preservation mode is turned off* est normal en environnement de développement.

### 3.2 Serveur de configuration : `GET /calcul-service/dev`

Adresse : `http://localhost:9999/calcul-service/dev` (étape C.5, requête 2)

<img width="958" height="1078" alt="Capture d&#39;écran 2026-11-24 145138" src="https://github.com/user-attachments/assets/7cc364ca-0360-4453-8312-8262c7227497" />

**Description :** le serveur renvoie un document JSON dont les champs principaux sont :

- `name` : `calcul-service` et `profiles` : `["dev"]` (la question posée) ;
- `label` : `null` (branche par défaut) ;
- `version` : `2148a75e60ddb119a6adfed878dd9147404a8f14`, l'identifiant du commit Git servi ;
- `propertySources` : trois sources, **de la plus spécifique à la plus générale**.

| Ordre | Fichier du dépôt | Propriétés |
|---|---|---|
| 1 | `calcul-service-dev.properties` | `calcul.max-operande=100`, `calcul.message=Profil dev : operandes limites a 100` |
| 2 | `calcul-service.properties` | `calcul.max-operande=2000`, `calcul.message=Limite relevee a 2000 (modification E.1)` |
| 3 | `application.properties` | réglages `eureka.*`, `spring.cloud.loadbalancer.cache.ttl=5s`, `server.forward-headers-strategy=framework`, `calculatrice.equipe=Equipe Calculatrice - FSS (modification E.3)` |

**Ce que cette capture prouve :**
- Le serveur lit bien le dépôt local `file:///C:/master/calculatrice-config-repo/`.
- Les modifications des étapes **E.1** (limite relevée à 2000) et **E.3** (nom de l'équipe) ont été validées dans Git et sont déjà visibles côté serveur, sans redémarrage de celui-ci.
- `calcul.max-operande` apparaît deux fois (100 et 2000) : le client retiendra **100**, la valeur de la source la plus spécifique (profil + service).
- Les valeurs sont des chaînes de caractères et les `${...}` ne sont pas remplacés par le serveur.

### 3.3 Routes dynamiques de la passerelle

Adresse : `http://localhost:8888/actuator/gateway/routes` (étape D.6, requête 4)

<img width="957" height="1078" alt="Capture d&#39;écran 2026-11-24 145356" src="https://github.com/user-attachments/assets/a42355c2-ce3b-468d-aaa7-7985636fd490" />


**Description :** la passerelle a créé automatiquement **quatre routes** à partir de l'annuaire Eureka. Chacune a la même forme :

- prédicat `Paths: [/<service>/**]` ;
- filtre `RewritePath /<service>/?(?<remaining>.*) = '/${remaining}'` qui retire le préfixe du service ;
- destination `lb://<SERVICE>` (répartition de charge via le LoadBalancer).

| Route | Destination | `management.port` (metadata) |
|---|---|---|
| `/calcul-service/**` | `lb://CALCUL-SERVICE` | 8083 |
| `/gateway-service/**` | `lb://GATEWAY-SERVICE` | 8888 |
| `/historique-service/**` | `lb://HISTORIQUE-SERVICE` | 8082 |
| `/config-service/**` | `lb://CONFIG-SERVICE` | 9999 |

**Ce que cette capture prouve :**
- La route `ReactiveCompositeDiscoveryClient_CONFIG-SERVICE` existe : la passerelle expose donc aussi le serveur de configuration (`GET /config-service/calcul-service/default`).
- C'est un point de sécurité à noter (question D.3) : n'importe quel client de la passerelle pourrait lire la configuration de tous les microservices.

### 3.4 `GET /calcul/config` à travers la passerelle

Requête : `GET http://localhost:8888/calcul-service/calcul/config`, envoyée depuis Swagger UI de la passerelle (étape D.6, requête 1)

<img width="952" height="1078" alt="Capture d&#39;écran 2026-11-24 150008" src="https://github.com/user-attachments/assets/554462c8-6c75-4500-b6bf-4e5362e2efc6" />


**Description :** réponse **200 OK** au format JSON :

```json
{
  "service": "calcul-service",
  "port": 8083,
  "profil": "default",
  "maxOperande": 2000,
  "message": "Limite relevee a 2000 (modification E.1)",
  "equipe": "Equipe Calculatrice - FSS (modification E.3)"
}
```

**Ce que cette capture prouve :**
- Le microservice `calcul-service` (instance 8083) a bien reçu sa configuration du serveur : `maxOperande`, `message` et `equipe` n'existent pas dans son fichier local, ils viennent du dépôt Git.
- Les valeurs correspondent aux commits **E.1** (2000) et **E.3** (nom d'équipe modifié) : la configuration modifiée a bien été rechargée par le microservice.
- Le `ConfigController` avec `@Value` et `@RefreshScope` fonctionne : le contrôleur lit les propriétés de l'environnement sans se soucier de leur provenance.
- La requête passe par la passerelle (port 8888) : le routage dynamique `lb://CALCUL-SERVICE` fonctionne.
- Le profil est `default` : à ce moment, l'instance n'est pas encore lancée avec `--spring.profiles.active` (partie F).

### 3.5 Limite de l'historique : réponse `409 Conflict`

Requête : `POST http://localhost:8082/operations` avec le corps `{"operateur":"somme","a":1,"b":1}` (étape E.3, requête 3)

<img width="952" height="1077" alt="Capture d&#39;écran 2026-11-24 150107" src="https://github.com/user-attachments/assets/14ac29bc-60ff-45ae-a961-0145923ad13d" />

**Description :** la réponse est **409 Conflict** avec le corps :

```json
{ "erreur": "Historique plein : 2 operations au maximum" }
```

**Ce que cette capture prouve :**
- La propriété `historique.max-operations=2`, modifiée dans `historique-service.properties` (commit E.3), est bien appliquée : l'historique contient déjà deux opérations et refuse la troisième.
- La classe `HistoriqueParams` (`@ConfigurationProperties(prefix = "historique")`) a été **re-remplie automatiquement** après `POST /actuator/refresh`, sans redémarrage du service et sans `@RefreshScope`.
- Le message `2 operations au maximum` vient de `params.getMaxOperations()` : la valeur du dépôt Git agit directement sur la logique métier.
- Le statut 409 signifie que la requête est correcte, mais que l'état actuel du serveur ne permet pas de l'exécuter.



## 4. Tableau récapitulatif des tests

| Étape | Test | Résultat | Capture |
|---|---|---|---|
| C.5 | `GET :9999/calcul-service/dev` | 3 sources, `max-operande` = 100 en tête | 3.2 |
| D.4 / D.6 | Enregistrement dans Eureka | 4 services `UP` | 3.1 |
| D.6 | `GET :8888/actuator/gateway/routes` | 4 routes dont CONFIG-SERVICE | 3.3 |
| D.6 | `GET :8888/calcul-service/calcul/config` | 200, configuration issue du dépôt Git | 3.4 |
| E.3 | `POST :8082/operations` (historique plein) | 409, limite de 2 opérations | 3.5 |

---

## 5. Historique Git du dépôt de configuration

```
git log --oneline
<coller ici la sortie : au moins 3 commits (B.2, E.1, E.3)>
```

---

## 6. Réponses aux questions

### Partie A : conception

**A.4.1** Pourquoi `historique-service` ne peut-il pas obtenir l'adresse du serveur de configuration de l'annuaire ?

> Réponse : *à compléter*

**A.4.2** Le serveur de configuration tombe en panne : les calculs continuent-ils ? Et si l'on relance `calcul-service` ?

> Réponse : *à compléter*

**A.4.3** Deux instances, refresh envoyé à une seule : que renvoie `GET /calcul/config` ? Quel problème ?

> Réponse : *à compléter*

### Partie B

**B.1** Quel identifiant chaque instance de `calcul-service` déclare-t-elle à l'annuaire, et où trouve-t-elle les valeurs à substituer ?

> Réponse : *à compléter*

### Partie C

**C.1** Dans la requête `/calcul-service/dev`, `calcul.max-operande` apparaît deux fois (100 et 1000/2000). Laquelle le client retient-il ?

> Réponse : le client retient **100**, la valeur de `calcul-service-dev.properties`. Les sources sont classées de la plus spécifique à la plus générale et le client s'arrête à la première définition trouvée. Cela correspond à la priorité 2 du tableau A.2 (dépôt Git, fichier service + profil), qui l'emporte sur la priorité 3 (`calcul-service.properties`).

**C.2** Un service inconnu ne provoque pas d'erreur 404 : avantage ou inconvénient ?

> Réponse : *à compléter*

### Partie D

**D.1** Que répondrait `/actuator/env/server.port` et `/actuator/env/spring.application.name` ?

> Réponse : *à compléter*

**D.2** Expérience : arrêt de `config-service`, relance de `calcul-service` avec et sans `optional:`.

> Réponse : *à compléter*

**D.3** Deux moyens d'empêcher n'importe quel client de lire la configuration via la passerelle.

> Réponse : *à compléter*

### Partie E

**E.1** Pourquoi le serveur de configuration n'a-t-il rien à recharger lors d'un refresh ?

> Réponse : *à compléter*

**E.2** Tableau : ce qui est relu après un refresh.

| Mécanisme | Relu après `/actuator/refresh` ? |
|---|---|
| `@Value` dans un bean `@RefreshScope` | *à compléter* |
| `@Value` dans un bean ordinaire | *à compléter* |
| Attribut d'un bean `@ConfigurationProperties` | *à compléter* |

**E.3** Modification non validée (sans `git commit`) : le serveur la voit-il ?

> Réponse : *à compléter*

### Partie F

**F.1** D'où viennent `calculatrice.equipe` et les réglages `eureka.instance.*` pour l'instance prod ?

> Réponse : *à compléter*

**F.2** Quel fichier créer pour que la production reprenne le battement de cœur Eureka par défaut (30 s) ?

> Réponse : *à compléter*

---

## 7. Conclusion

Spring Cloud Config permet de centraliser la configuration de tous les microservices dans un dépôt Git versionné. Les réglages communs sont écrits une seule fois, les profils `dev` et `prod` distinguent les environnements, et `POST /actuator/refresh` applique une modification sans redémarrage. Les limites observées : chaque instance doit être rafraîchie séparément, seuls les beans `@RefreshScope` ou `@ConfigurationProperties` suivent le refresh, et le serveur de configuration doit être protégé car il expose toutes les propriétés.
