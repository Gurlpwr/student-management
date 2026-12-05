# Interface Angular — Départements

Interface Angular autonome pour consommer les opérations CRUD du module Département Spring Boot.

## Prérequis

- Node.js 20.19+ (ou 22.12+) et npm
- API Spring Boot démarrée sur `http://localhost:8089`
- MySQL accessible à l’application

## Démarrer en local

Depuis ce dossier :

```powershell
npm install
npm start
```

Ouvrir <http://localhost:4200>. L’interface appelle l’API avec son contexte `/student` et le chemin existant `/Depatment` (orthographe conservée côté serveur).

La configuration de l’URL API se trouve dans `src/environments/environment.ts`. Le contrôleur Spring autorise déjà l’origine `http://localhost:4200`.

## Déploiement EKS

Le Jenkinsfile construit et pousse les images backend et frontend, puis déploie les manifests Kubernetes. Nginx sert Angular et relaie `/student/` au service interne `student-management-service`, ce qui garde l’API sur la même origine côté navigateur.

Avant le premier déploiement, exécuter `terraform plan` puis `terraform apply` depuis le dossier `terraform` pour autoriser le NodePort `30080` dans le groupe de sécurité EKS. Examiner le plan avant de confirmer : il doit ajouter uniquement la règle d’entrée pour le frontend. Ensuite, pousser le Jenkinsfile et les manifests sur la branche `departement`.

L’interface est accessible à `http://<IP-PUBLIQUE-D’UN-NŒUD-EKS>:30080`. Le port backend `30089` reste exposé pour les tests existants. Cette configuration HTTP/NodePort est destinée à la démonstration ; une mise en production devrait utiliser TLS, un Ingress et une règle réseau limitée.

## Opérations prises en charge

- Liste et recherche des départements
- Création, modification et suppression
- Messages de chargement, de succès et d’erreur API

Vérifier la compilation de production avec `npm run build`.
