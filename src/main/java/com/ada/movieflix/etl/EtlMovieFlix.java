package com.ada.movieflix.etl;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class EtlMovieFlix {

    record Movie(int id, String title, String genre, int releaseYear) {}
    record User(int id, String name, int age, String ageGroup, String country) {}
    record Rating(int id, int userId, int movieId, int rating, LocalDate ratedAt) {}

    public static void main(String[] args) throws Exception {
        boolean dryRun = args.length > 0 && args[0].equals("--dry-run");

        // 1. EXTRACT: lê os arquivos brutos do Data Lake
        List<String> rawMovies = Files.readAllLines(Path.of("datalake/movies.csv"));
        List<String> rawUsers = Files.readAllLines(Path.of("datalake/users.csv"));
        List<String> rawRatings = Files.readAllLines(Path.of("datalake/ratings.csv"));

        // 2. TRANSFORM: higienização, padronização, LGPD e regras de negócio
        List<Movie> movies = rawMovies.stream()
                .skip(1)
                .map(l -> l.split(",", -1))
                .filter(c -> !vazio(c[0]) && !vazio(c[1]) && !vazio(c[2]) && !vazio(c[3]))
                .map(c -> new Movie(
                        Integer.parseInt(c[0].trim()),
                        c[1].trim(),
                        c[2].trim(),
                        Integer.parseInt(c[3].trim())))
                .toList();

        List<User> users = rawUsers.stream()
                .skip(1)
                .map(l -> l.split(",", -1))
                .filter(c -> !vazio(c[0]) && !vazio(c[1]) && !vazio(c[2]) && !vazio(c[3]))
                .map(c -> {
                    int age = Integer.parseInt(c[2].trim());
                    return new User(
                            Integer.parseInt(c[0].trim()),
                            mascarar(c[1].trim()), // Pseudonimização LGPD
                            age,
                            classificarFaixaEtaria(age),
                            c[3].trim());
                })
                .toList();

        Set<Integer> validMovieIds = movies.stream().map(Movie::id).collect(Collectors.toSet());
        Set<Integer> validUserIds = users.stream().map(User::id).collect(Collectors.toSet());

        List<Rating> ratings = rawRatings.stream()
                .skip(1)
                .map(l -> l.split(",", -1))
                .filter(c -> !vazio(c[0]) && !vazio(c[1]) && !vazio(c[2]) && !vazio(c[3]) && !vazio(c[4]))
                .map(c -> new Rating(
                        Integer.parseInt(c[0].trim()),
                        Integer.parseInt(c[1].trim()),
                        Integer.parseInt(c[2].trim()),
                        Integer.parseInt(c[3].trim()),
                        LocalDate.parse(c[4].trim().substring(0, 10))))
                .filter(r -> r.rating() >= 1 && r.rating() <= 5) // Descarta notas inválidas (ex: 99)
                .filter(r -> validUserIds.contains(r.userId()) && validMovieIds.contains(r.movieId()))
                .toList();

        System.out.printf("Filmes: %d brutos -> %d válidos%n", rawMovies.size() - 1, movies.size());
        System.out.printf("Usuários: %d brutos -> %d válidos%n", rawUsers.size() - 1, users.size());
        System.out.printf("Avaliações: %d brutas -> %d válidas%n", rawRatings.size() - 1, ratings.size());

        if (dryRun) {
            System.out.println("\n[DRY-RUN] Amostra de usuários pseudonimizados:");
            users.stream().limit(3).forEach(System.out::println);
            return;
        }

        // 3. LOAD: cria schema/views e carrega no Data Warehouse (PostgreSQL)
        String url = System.getenv().getOrDefault("DB_URL", "jdbc:postgresql://localhost:5432/movieflix");
        String user = System.getenv().getOrDefault("DB_USER", "movieflix");
        String pass = System.getenv().getOrDefault("DB_PASSWORD", "movieflix");

        String ddl = Files.readString(Path.of("sql/dw.sql"));

        try (Connection cn = DriverManager.getConnection(url, user, pass)) {
            cn.setAutoCommit(false);

            try (Statement st = cn.createStatement()) {
                st.execute(ddl);
            }

            try (PreparedStatement psMovie = cn.prepareStatement(
                    "INSERT INTO dim_movies (movie_id, title, genre, release_year) VALUES (?,?,?,?) ON CONFLICT (movie_id) DO NOTHING")) {
                for (Movie m : movies) {
                    psMovie.setInt(1, m.id());
                    psMovie.setString(2, m.title());
                    psMovie.setString(3, m.genre());
                    psMovie.setInt(4, m.releaseYear());
                    psMovie.addBatch();
                }
                psMovie.executeBatch();
            }

            try (PreparedStatement psUser = cn.prepareStatement(
                    "INSERT INTO dim_users (user_id, name, age, age_group, country) VALUES (?,?,?,?,?) ON CONFLICT (user_id) DO NOTHING")) {
                for (User u : users) {
                    psUser.setInt(1, u.id());
                    psUser.setString(2, u.name());
                    psUser.setInt(3, u.age());
                    psUser.setString(4, u.ageGroup());
                    psUser.setString(5, u.country());
                    psUser.addBatch();
                }
                psUser.executeBatch();
            }

            try (PreparedStatement psRating = cn.prepareStatement(
                    "INSERT INTO fato_ratings (rating_id, user_id, movie_id, rating, rated_at) VALUES (?,?,?,?,?) ON CONFLICT (rating_id) DO NOTHING")) {
                for (Rating r : ratings) {
                    psRating.setInt(1, r.id());
                    psRating.setInt(2, r.userId());
                    psRating.setInt(3, r.movieId());
                    psRating.setInt(4, r.rating());
                    psRating.setObject(5, r.ratedAt());
                    psRating.addBatch();
                }
                psRating.executeBatch();
            }

            cn.commit();
            System.out.println("Carga concluída com sucesso no Data Warehouse e Data Marts atualizados!");
        }
    }

    static boolean vazio(String s) {
        return s == null || s.isBlank() || s.trim().equalsIgnoreCase("NULL");
    }

    static String mascarar(String nome) {
        StringBuilder sb = new StringBuilder();
        for (String parte : nome.split("\\s+")) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(parte.charAt(0)).append("***");
        }
        return sb.toString();
    }

    static String classificarFaixaEtaria(int age) {
        if (age < 18) return "Menor de 18";
        if (age <= 25) return "18-25 anos";
        if (age <= 35) return "26-35 anos";
        if (age <= 50) return "36-50 anos";
        return "Acima de 50";
    }
}