\# HabitFlow — Initialisation du staging



\## Infrastructure



Le staging utilise Kubernetes Docker Desktop, dans le

namespace isolé `habitflow`.



Terraform provisionne le namespace et le secret PostgreSQL

`hf-db`. L'état Terraform et les secrets sont conservés

hors du dépôt Git.



\## SMTP de recette



Mailpit permet de tester l'envoi des emails et l'activation

des comptes sans envoyer de messages réels.



Provisionnement par un administrateur du cluster :



```powershell

kubectl --context docker-desktop apply -f infra/k8s/mailpit.yml

```



Configuration Spring Boot :



\- MAIL\_HOST=hf-mailpit

\- MAIL\_PORT=1025

\- MAIL\_SMTP\_AUTH=false

\- MAIL\_STARTTLS=false



Consultation locale des emails :



```powershell

kubectl --context docker-desktop -n habitflow port-forward --address 127.0.0.1 deployment/hf-mailpit 8026:8025

```



Interface : http://localhost:8026



Les messages sont temporaires. Mailpit est réservé au staging.



\## Agent Azure DevOps



Pool : habitflow-staging-windows



Agent : habitflow-sara-pc



L'agent fonctionne sous un compte Windows non administrateur,

avec un kubeconfig limité au namespace habitflow.



Le token Kubernetes temporaire doit être renouvelé avant

expiration. L'agent doit rester en ligne pendant la livraison.



\## Secrets requis



\- hf-db : connexion PostgreSQL

\- hf-backend : configuration applicative

\- hf-ghcr : authentification en lecture de GHCR



Aucune valeur de secret ne doit être versionnée.

