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
