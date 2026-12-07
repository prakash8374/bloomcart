# BloomCart: Spring Boot microservices + React + PostgreSQL

| Container                  | Tech                  | Port  | Responsibility                                   |
|----------------------------|-----------------------|-------|--------------------------------------------------|
| bloomcart-ui               | React (Vite) + nginx  | 8088  | UI + API gateway (routes /api/* to services)     |
| bloomcart-user-service     | Spring Boot 3, JPA    | 8081  | Signup, login/logout, token validation, account  |
| bloomcart-product-service  | Spring Boot 3, JPA    | 8082  | Catalogue (categories), cart, checkout, orders   |
| bloomcart-postgres         | PostgreSQL 16         | 5432  | `userdb` + `productdb` (one DB per service)      |

- Shop sections: **Electronics, Clothes, Slippers, Men, Women** + search
  (`GET /api/products?category=Clothes&gender=Women&q=saree`).
- New users sign up on the first screen (`POST /api/auth/signup`); passwords are stored as BCrypt hashes.
  A demo account `admin / admin123` also exists.
- Data lives in the Docker volume `mini-ecommerce_pgdata`, so it survives restarts.
- product-service calls user-service (`/api/auth/validate`) to authenticate every cart/order request.

## How it works

```
Browser ──► frontend (nginx)
              ├── /api/auth, /api/account               ──► user-service    ──► userdb
              └── /api/products, /api/cart, /api/orders ──► product-service ──► productdb
                                                                  │
                                                                  └── "is this token valid?" ──► user-service
```

The browser only ever talks to the frontend. nginx serves the React page and forwards each `/api/...`
request to the right service (see [frontend/nginx.conf](frontend/nginx.conf)).

Example: adding an item to the cart.
1. **Log in.** `POST /api/auth/login` goes to user-service, which checks the BCrypt password, creates a
   session token in the `sessions` table and returns it. The page keeps the token.
2. **Add to cart.** `POST /api/cart` with the token goes to product-service.
3. **Check the token.** product-service asks user-service `/api/auth/validate`. If the token is valid, it
   saves the item in `cart_items`.
4. **Check out.** `POST /api/cart/checkout` turns the cart into rows in `orders` and `order_lines`.

Things that matter when deploying:
- **No state in memory.** Sessions live in Postgres, so any copy of a service can handle any request.
  That is what makes running several replicas safe.
- **Tables are created automatically.** Each service creates its own tables on startup
  (`spring.jpa.hibernate.ddl-auto=update`).
- **The catalogue is rewritten on every start.** product-service writes it under fixed IDs. On an
  empty database, two copies starting together can both try to insert it. The loser fails with a
  duplicate-key error, and Kubernetes restarts it once; after that it starts normally.
- **The demo user is created on an empty database.** user-service adds `admin` only if it doesn't exist.
- **Configuration comes from environment variables:** `DB_URL`, `DB_USER`, `DB_PASSWORD`, and for
  product-service `USER_SERVICE_URL`. The defaults point at `localhost`.
- **Two-stage Dockerfiles.** Each Dockerfile builds with Maven or npm, then copies only the result into a
  small runtime image.

```bash
docker compose up -d --build     # build & start      -> http://localhost:8088
docker compose logs -f           # follow logs
docker compose down              # stop (data kept)
docker compose down -v           # stop AND delete database volume
```

## Public access (Tailscale Funnel, permanent URL)
The `funnel` container (Tailscale) publishes the UI at a fixed `https://bloomcart.<tailnet>.ts.net` URL.

One-time setup:
1. Create a free account at https://login.tailscale.com
2. Admin console -> DNS: enable **MagicDNS** and **HTTPS Certificates**
3. Admin console -> Settings -> Keys -> **Generate auth key**
4. Put it in `.env` next to docker-compose.yml: `TS_AUTHKEY=tskey-auth-...`
5. `docker compose up -d funnel`
6. Admin console -> Machines -> bloomcart -> **Disable key expiry** (otherwise it logs out after 180 days)

```bash
docker exec bloomcart-funnel tailscale funnel status   # shows the public URL
docker compose stop funnel                             # take the site offline
docker compose start funnel                            # back online (same URL)
```

The old random-URL Cloudflare quick tunnel is still available: `docker compose --profile cloudflare up -d tunnel`

## Kubernetes (Docker Desktop or minikube)

The manifests in [k8s/](k8s/) run the same four parts in a `bloomcart` namespace:

| File | Creates |
|---|---|
| [00-namespace.yaml](k8s/00-namespace.yaml) | The `bloomcart` namespace, keeping all of BloomCart's resources together. |
| [10-postgres.yaml](k8s/10-postgres.yaml) | **Secret**: database username and password.<br>**ConfigMap**: the init SQL that creates `userdb` and `productdb`.<br>**StatefulSet**: Postgres with a 1 GiB volume that survives pod restarts.<br>**Service**: `postgres`. |
| [20-user-service.yaml](k8s/20-user-service.yaml), [20-product-service.yaml](k8s/20-product-service.yaml) | **Deployments** (2 replicas each): an init container waits until Postgres is ready; TCP health checks; memory limits.<br>**Services**: `user-service:8081`, `product-service:8082`. |
| [30-frontend.yaml](k8s/30-frontend.yaml) | **Deployment**: nginx, 2 replicas.<br>**Service**: type `LoadBalancer` on port 80, with node port 30088. |

nginx needs no Kubernetes-specific config. Inside the cluster a Service's name works as a hostname, and the
Service names match the hostnames nginx already uses (`user-service:8081`, `product-service:8082`).

**Replicas.** The frontend and both Java services run 2 copies, so one crashed or restarting pod doesn't take
the site down. Postgres stays at 1: a second database pod would be a separate, empty database, not a copy.
On a single-node cluster this doesn't protect against the node itself going down.

The images are built locally and used directly, with no registry. The manifests use the `1.0` tag with
`imagePullPolicy: IfNotPresent`.

### Docker Desktop Kubernetes
Enable it in Docker Desktop → **Settings → Kubernetes**. Then:
```bash
kubectl config use-context docker-desktop
for s in user-service product-service frontend; do docker build -t bloomcart/$s:1.0 $s; done
kubectl apply -f k8s/
kubectl -n bloomcart get pods          # wait until all are Running and 1/1
```
Open **http://localhost**. Docker Desktop publishes `LoadBalancer` Services there; the node port is not
reachable from the Mac on its multi-node cluster. The pods are also visible in Docker Desktop's
**Kubernetes** view (namespace `bloomcart`).

### minikube
```bash
kubectl config use-context minikube
for s in user-service product-service frontend; do minikube image build -t bloomcart/$s:1.0 $s; done
kubectl apply -f k8s/
minikube service frontend -n bloomcart   # opens the UI; keep the terminal open
```
With the Docker driver on macOS the node port can't be reached directly. Use `minikube service`, or
`kubectl -n bloomcart port-forward svc/frontend 8090:80`. To see pods in a browser, run `minikube dashboard`.

### Everyday commands
```bash
kubectl -n bloomcart get pods                              # status (READY 1/1, STATUS Running)
kubectl -n bloomcart logs deploy/product-service -f        # logs
kubectl -n bloomcart describe pod <pod-name>               # events, e.g. failed health checks
kubectl -n bloomcart scale deploy/user-service --replicas=3  # scale by hand (reset by the next apply)

# after a code change: rebuild the image, then restart that service
docker build -t bloomcart/product-service:1.0 product-service   # minikube: minikube image build ...
kubectl -n bloomcart rollout restart deploy/product-service

kubectl delete namespace bloomcart                         # remove everything, including database data
```

## Branches
- `main`: the Docker Compose setup.
- `minikube-deploy`: adds the Kubernetes manifests in `k8s/` and this documentation.
- `render-deploy`: a prepared but never deployed [Render](https://render.com) Blueprint.
  - It reads configuration from environment variables and uses free web services, with the backends
    reached through their public URLs.
  - It's kept for reference and isn't needed for Docker Compose or Kubernetes.
