-- ==========================================
-- 1. DATA WAREHOUSE (Tabelas Tratadas)
-- ==========================================
CREATE TABLE IF NOT EXISTS dim_movies (
                                          movie_id     INT PRIMARY KEY,
                                          title        TEXT NOT NULL,
                                          genre        TEXT NOT NULL,
                                          release_year INT
);

CREATE TABLE IF NOT EXISTS dim_users (
                                         user_id   INT PRIMARY KEY,
                                         name      TEXT NOT NULL,
                                         age       INT NOT NULL,
                                         age_group TEXT NOT NULL,
                                         country   TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS fato_ratings (
                                            rating_id INT PRIMARY KEY,
                                            user_id   INT NOT NULL REFERENCES dim_users(user_id),
    movie_id  INT NOT NULL REFERENCES dim_movies(movie_id),
    rating    INT NOT NULL CHECK (rating BETWEEN 1 AND 5),
    rated_at  DATE NOT NULL
    );

-- ==========================================
-- 2. DATA MART (Visões de Negócio)
-- ==========================================

-- Visão 1: Top 10 filmes mais bem avaliados por gênero
CREATE OR REPLACE VIEW mart_top_filmes_por_genero AS
WITH ranking AS (
    SELECT
        m.genre AS genero,
        m.title AS filme,
        COUNT(r.rating_id) AS total_avaliacoes,
        ROUND(AVG(r.rating), 2) AS nota_media,
        ROW_NUMBER() OVER (
            PARTITION BY m.genre
            ORDER BY AVG(r.rating) DESC, COUNT(r.rating_id) DESC
        ) AS posicao_no_genero
    FROM dim_movies m
    JOIN fato_ratings r ON r.movie_id = m.movie_id
    GROUP BY m.genre, m.movie_id, m.title
)
SELECT genero, posicao_no_genero, filme, total_avaliacoes, nota_media
FROM ranking
WHERE posicao_no_genero <= 10;

-- Visão 2: Nota média por faixa etária dos usuários
CREATE OR REPLACE VIEW mart_nota_media_por_faixa_etaria AS
SELECT
    u.age_group AS faixa_etaria,
    COUNT(r.rating_id) AS total_avaliacoes,
    ROUND(AVG(r.rating), 2) AS nota_media
FROM dim_users u
         JOIN fato_ratings r ON r.user_id = u.user_id
GROUP BY u.age_group
ORDER BY nota_media DESC;

-- Visão 3: Número de avaliações por país
CREATE OR REPLACE VIEW mart_avaliacoes_por_pais AS
SELECT
    u.country AS pais,
    COUNT(DISTINCT u.user_id) AS usuarios_ativos,
    COUNT(r.rating_id) AS total_avaliacoes,
    ROUND(AVG(r.rating), 2) AS nota_media
FROM dim_users u
         JOIN fato_ratings r ON r.user_id = u.user_id
GROUP BY u.country
ORDER BY total_avaliacoes DESC;

-- ==========================================
-- 3. CONSULTAS ANALÍTICAS (Insights)
-- ==========================================

-- Pergunta 1: Quais os 5 filmes mais populares?
SELECT
    m.title AS filme,
    m.genre AS genero,
    COUNT(r.rating_id) AS total_avaliacoes,
    ROUND(AVG(r.rating), 2) AS nota_media
FROM dim_movies m
         JOIN fato_ratings r ON r.movie_id = m.movie_id
GROUP BY m.movie_id, m.title, m.genre
ORDER BY total_avaliacoes DESC, nota_media DESC
    LIMIT 5;

-- Pergunta 2: Qual gênero tem a melhor avaliação média?
SELECT
    m.genre AS genero,
    COUNT(r.rating_id) AS total_avaliacoes,
    ROUND(AVG(r.rating), 2) AS nota_media
FROM dim_movies m
         JOIN fato_ratings r ON r.movie_id = m.movie_id
GROUP BY m.genre
ORDER BY nota_media DESC, total_avaliacoes DESC
    LIMIT 1;

-- Pergunta 3: Qual país assiste mais filmes?
SELECT * FROM mart_avaliacoes_por_pais LIMIT 1;