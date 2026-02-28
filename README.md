# AICodeMentor 🤖🎓

**AICodeMentor** est une plateforme éducative innovante développée dans le cadre du projet de Master 1 "Java Avancé" (2025-2026). Elle permet d'assister la création et la résolution d'exercices de programmation grâce à l'Intelligence Artificielle générative exécutée localement.

Projet réalisé par **Lucas BENESBY** et **Ryad MEGHACHI**.

## 🎯 Fonctionnalités Principales

### 👨‍🏫 Espace Enseignant (Création)
- **Génération assistée par IA :** Création d'exercices complets (énoncé, code à trous, solution de référence, tests unitaires) à partir d'une simple description textuelle.
- **Édition et validation :** Possibilité de retoucher le code généré. Le système vérifie que la solution passe tous les tests avant d'autoriser la publication.

### 🎓 Espace Étudiant (Résolution)
- **Environnement de codage intégré :** Éditeur professionnel (Monaco Editor) directement dans le navigateur.
- **Exécution isolée et asynchrone :** Les soumissions sont compilées et testées dans des processus séparés isolés avec un retour immédiat sur les erreurs (gestion du Line Offset).
- **Mentorat Intelligent :** En cas d'échec aux tests, l'étudiant peut demander un indice personnalisé à l'IA, qui analyse son code sans lui donner la solution directe.
- **Tableau de bord :** Suivi de la progression, statistiques de réussite, calcul de la persévérance et de la série d'activité en cours.

## 🛠️ Spécificités Techniques & Architecture

L'application suit une architecture centralisée (monorepo) : le front-end est construit et servi par le serveur back-end, le tout packagé dans un seul exécutable.

* **Backend & Serveur Web :** Java 25 propulsé par **Helidon MP 4.2.6**.
* **Concurrence :** Utilisation intensive des **Threads Virtuels** pour gérer la validation du code étudiant et les requêtes LLM de manière asynchrone sans saturer le serveur.
* **Base de Données :** **HSQLDB** (Embedded) orchestrée via **JPA / Hibernate**. Les données sont persistées localement.
* **Frontend :** **React 19.1** (TypeScript) & **Bulma CSS**, encapsulé automatiquement dans le build Java.
* **Moteur IA Local :** Modèle Qwen-coder au format GGUF, intégré via des bindings natifs pour garantir la confidentialité et des performances optimales.

## 🚀 Comment lancer le projet en local

### 1. Prérequis
- **Java 25** (JDK)
- **Maven** (version 3.9+)
- **Node.js & npm** (nécessaires uniquement lors du build Maven pour le frontend)

### 2. Construire le projet (Build)
Ouvrez un terminal à la racine du projet et lancez la compilation Maven. Cette commande va automatiquement compiler le front-end React et le back-end Helidon pour générer un exécutable unique :

```bash
mvn clean package
```

### 3. Démarrer l'application (Optimisation Matérielle)
L'application détecte la puissance de calcul disponible au lancement. Selon votre matériel, utilisez l'une des commandes suivantes pour exécuter le fichier `.jar` généré :

**🟢 Option A : Accélération NVIDIA (Recommandé si disponible)**
```bash
java "-Dde.kherud.llama.lib.path=./libs/nvidia/" -jar target/aicodementor-backend.jar
```

**🔵 Option B : Accélération Intel**
```bash
java "-Dde.kherud.llama.lib.path=./libs/intel/" -jar target/aicodementor-backend.jar
```

**⚪ Option C : Fallback CPU (Processeur uniquement)**
*À utiliser si vous n'avez pas de GPU compatible. Lancement sans argument spécifique.*
```bash
java -jar target/aicodementor-backend.jar
```

### 4. Accès à l'application
Une fois le serveur démarré, ouvrez votre navigateur web à l'adresse suivante :
👉 **http://localhost:7001/#/login**

Pour la première utilisation, cliquez sur **"Créer un compte"** pour générer un profil Étudiant ou Enseignant (l'authentification se fait sans mot de passe pour faciliter les tests).

---
**Documentation API :** Les endpoints REST (documentés via OpenAPI 3) peuvent être explorés directement via l'interface Swagger UI intégrée au backend.