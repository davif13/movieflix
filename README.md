# MovieFlix Analytics

Projeto final desenvolvido em **Java 21** e **Spring Boot**, integrando uma aplicação web conteinerizada com proxy reverso **Nginx**, esteira de **CI/CD no GitHub Actions** com publicação no **Docker Hub**, e um ecossistema completo de dados (**Data Lake → ETL → Data Warehouse → Data Mart**) sobre **PostgreSQL 16**.

---

## 1. Arquitetura da Solução

```text
                        ┌───────────────────────────────────────┐
                        │        Pipeline CI/CD (GitHub)        │
                        │  mvn verify -> Docker Build -> Smoke  │
                        │        Test -> Push Docker Hub        │
                        └───────────────────┬───────────────────┘
                                            │
Cliente HTTP ──▶ Nginx (Porta 8080:80) ──▶ Spring Boot App (Porta 8080)
                        │                           │
                        │                   ┌───────▼────────┐
                        └──────────────────▶│ PostgreSQL 16  │
                                            │ (OLTP + DW/DM) │
                                            └───────▲────────┘
                                                    │
             Data Lake (datalake/*.csv) ──▶ EtlMovieFlix.java (JDBC)
```

### Componentes
1. **Aplicação Web (`com.ada.movieflix`):** API REST em Spring Boot 3.4 (Web, Data JPA, PostgreSQL Driver, Actuator) para cadastro de filmes (`POST /filmes`, `GET /filmes`) e avaliação com notas de 1 a 5 (`POST /filmes/{id}/avaliacoes`, `GET /filmes/{id}/avaliacoes`), calculando automaticamente a média por filme.
2. **Contêineres e Proxy Reverso (`Dockerfile`, `compose.yaml`, `nginx.conf`):**
   - Build *multi-stage* Maven (`maven:3.9-eclipse-temurin-21`) para runtime leve (`eclipse-temurin:21-jre`).
   - Nginx (`nginx:1.27`) atuando como proxy reverso na porta `8080` do host, encaminhando requisições para o DNS interno `http://app:8080` (com suporte a escalonamento horizontal via `--scale app=N`).
3. **Pipeline CI/CD (`.github/workflows/ci-cd.yml`):**
   - Executa testes automatizados (`mvn -B verify`) com JUnit e banco H2 em memória.
   - Constrói a imagem Docker e realiza *smoke test* validando `/actuator/health`.
   - Publica a imagem validada no Docker Hub (`davif13/movieflix:latest`).
4. **Engenharia de Dados (`datalake/`, `EtlMovieFlix.java`, `sql/dw.sql`):**
   - **Data Lake:** Arquivos brutos `movies.csv`, `users.csv` e `ratings.csv`.
   - **ETL em Java 21:** Utiliza `records` e `JDBC` (`PreparedStatement` em lote) para extrair os CSVs, higienizar registros nulos/inválidos, classificar faixas etárias, aplicar pseudonimização LGPD nos nomes de usuários e carregar de forma idempotente no Data Warehouse.
   - **Data Warehouse & Data Mart:** Tabelas normalizadas (`dim_movies`, `dim_users`, `fato_ratings`) e visões analíticas (`VIEW`) no PostgreSQL.

---

## 2. Estrutura do Projeto

```text
movieflix/
├── .github/workflows/ci-cd.yml   # Esteira de CI/CD (Testes, Build, Smoke Test, Push Docker Hub)
├── datalake/                     # Camada bruta (Data Lake)
│   ├── movies.csv
│   ├── users.csv
│   └── ratings.csv
├── sql/
│   └── dw.sql                    # DDL do Data Warehouse, Views do Data Mart e Queries Analíticas
├── src/
│   ├── main/java/com/ada/movieflix/
│   │   ├── MovieflixApplication.java
│   │   ├── Filme.java
│   │   ├── Avaliacao.java
│   │   ├── FilmeRepository.java
│   │   ├── AvaliacaoRepository.java
│   │   ├── FilmeController.java
│   │   └── etl/
│   │       └── EtlMovieFlix.java # Pipeline ETL (Extract, Transform, Load) via JDBC
│   └── test/                     # Testes automatizados (JUnit + MockMvc + H2)
├── compose.yaml                  # Orquestração PostgreSQL, Spring Boot e Nginx
├── Dockerfile                    # Build multi-stage da aplicação Java
├── nginx.conf                    # Configuração de proxy reverso e load balancer
└── pom.xml                       # Dependências Maven (Spring Boot 3.4.5, Java 21)
```

---

## 3. Como Executar

### Subir a Aplicação Web, Nginx e PostgreSQL
```bash
docker compose up -d --build
```

### Testar Endpoints da Aplicação (via Nginx)
```bash
# Cadastrar filme
curl -X POST http://localhost:8080/filmes \
  -H "Content-Type: application/json" \
  -d '{"titulo":"Central do Brasil","genero":"Drama","ano":1998}'

# Avaliar filme com nota (1 a 5)
curl -X POST http://localhost:8080/filmes/1/avaliacoes \
  -H "Content-Type: application/json" \
  -d '{"nota":5,"comentario":"Obra-prima do cinema nacional"}'

# Listar filmes com média de notas
curl http://localhost:8080/filmes

# Verificar healthcheck
curl http://localhost:8080/actuator/health
```

### Executar o Pipeline ETL (Data Lake → DW → Data Mart)
Com o contêiner `db` ativo (`docker compose up -d`), execute a classe `com.ada.movieflix.etl.EtlMovieFlix` (suporta o argumento `--dry-run` para pré-visualização sem gravação no banco).

### Consultar os Data Marts no PostgreSQL
```bash
# Top 10 filmes mais bem avaliados por gênero
docker compose exec db psql -U movieflix -d movieflix -c "SELECT * FROM mart_top_filmes_por_genero;"

# Nota média por faixa etária
docker compose exec db psql -U movieflix -d movieflix -c "SELECT * FROM mart_nota_media_por_faixa_etaria;"

# Avaliações por país
docker compose exec db psql -U movieflix -d movieflix -c "SELECT * FROM mart_avaliacoes_por_pais;"
```

---

## 4. Insights Analíticos Obtidos

- **Filmes mais populares (por volume de avaliações):** *Cidade de Deus* (4 avaliações, média 4.75), seguido por *Central do Brasil* (3 avaliações, média 4.67) e *Ainda Estou Aqui* (3 avaliações, média 5.00).
- **Gênero com melhor avaliação média:** *Drama* (média geral 4.83 entre 12 avaliações).
- **País que mais assiste filmes:** *Brasil* (6 usuários ativos e 15 avaliações registradas).