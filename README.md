# user-service

Customer organizations and user profiles (name, email, loginTime, jobTitle, companyName, currency, language, activityStatus, role, phone) and user lifecycle in Keycloak (create, role change, suspend). Publishes `user.events.v1`.

* Port: `8085` · OpenAPI: `http://localhost:8085/swagger-ui.html`
* Depends on released libraries `com.devicemon:event-contracts` and `com.devicemon:common` (GitHub Packages; for local work run `mvn install` in those repos, or `infra/scripts/build-all.sh`).
* Run the platform locally: see the `infra` repository.

```bash
mvn verify                      # unit + Testcontainers tests (Docker required)
mvn spring-boot:run             # needs Postgres, Kafka, Keycloak from infra/docker-compose.yml
```
