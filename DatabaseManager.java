import java.sql.*;
import java.util.*;

/**
 * Database Manager for Typing Tutor - Phase B
 * Manages SQLite database for user profiles and session history
 */
public class DatabaseManager {
    private static final String DB_URL = "jdbc:sqlite:typing_tutor.db";
    private Connection conn = null;

    public DatabaseManager() {
        initializeDatabase();
    }

    /**
     * Initialize database and create tables if they don't exist
     */
    public void initializeDatabase() {
        try {
            conn = DriverManager.getConnection(DB_URL);
            createTables();
            System.out.println("[DB] Database initialized successfully.");
        } catch (SQLException e) {
            System.out.println("[DB] Failed to initialize database: " + e.getMessage());
        }
    }

    /**
     * Create necessary tables
     */
    private void createTables() {
        String usersSQL = "CREATE TABLE IF NOT EXISTS users (" +
                "user_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "username TEXT UNIQUE NOT NULL," +
                "created_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                "total_sessions INTEGER DEFAULT 0," +
                "theme_preference TEXT DEFAULT 'dark'" +
                ");";

        String sessionsSQL = "CREATE TABLE IF NOT EXISTS sessions (" +
                "session_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "user_id INTEGER NOT NULL," +
                "session_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
                "total_words INTEGER," +
                "correct_words INTEGER," +
                "wrong_words INTEGER," +
                "accuracy_percent REAL," +
                "wpm REAL," +
                "duration_seconds INTEGER," +
                "language TEXT," +
                "FOREIGN KEY(user_id) REFERENCES users(user_id)" +
                ");";

        String mistakesSQL = "CREATE TABLE IF NOT EXISTS mistakes (" +
                "mistake_id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "session_id INTEGER NOT NULL," +
                "word TEXT," +
                "count INTEGER," +
                "FOREIGN KEY(session_id) REFERENCES sessions(session_id)" +
                ");";

        try (Statement stmt = conn.createStatement()) {
            stmt.execute(usersSQL);
            stmt.execute(sessionsSQL);
            stmt.execute(mistakesSQL);
            System.out.println("[DB] Tables created/verified successfully.");
        } catch (SQLException e) {
            System.out.println("[DB] Error creating tables: " + e.getMessage());
        }
    }

    /**
     * Create a new user
     */
    public int createUser(String username) {
        String sql = "INSERT INTO users(username) VALUES(?)";
        try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, username);
            pstmt.executeUpdate();
            try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    int userId = generatedKeys.getInt(1);
                    System.out.println("[DB] User created: " + username + " (ID: " + userId + ")");
                    return userId;
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error creating user: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Get user by username
     */
    public int getUserId(String username) {
        String sql = "SELECT user_id FROM users WHERE username = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, username);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("user_id");
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error getting user: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Get all users
     */
    public List<String> getAllUsers() {
        List<String> users = new ArrayList<>();
        String sql = "SELECT username FROM users ORDER BY created_date DESC";
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                users.add(rs.getString("username"));
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error getting users: " + e.getMessage());
        }
        return users;
    }

    /**
     * Save session statistics
     */
    public int saveSession(int userId, int totalWords, int correctWords, int wrongWords,
                          double accuracy, double wpm, int durationSeconds, String language) {
        String sql = "INSERT INTO sessions(user_id, total_words, correct_words, wrong_words, " +
                "accuracy_percent, wpm, duration_seconds, language) VALUES(?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setInt(1, userId);
            pstmt.setInt(2, totalWords);
            pstmt.setInt(3, correctWords);
            pstmt.setInt(4, wrongWords);
            pstmt.setDouble(5, accuracy);
            pstmt.setDouble(6, wpm);
            pstmt.setInt(7, durationSeconds);
            pstmt.setString(8, language);
            pstmt.executeUpdate();
            try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                if (generatedKeys.next()) {
                    int sessionId = generatedKeys.getInt(1);
                    System.out.println("[DB] Session saved (ID: " + sessionId + ")");
                    return sessionId;
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error saving session: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Save mistake record
     */
    public void saveMistake(int sessionId, String word, int count) {
        String sql = "INSERT INTO mistakes(session_id, word, count) VALUES(?, ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, sessionId);
            pstmt.setString(2, word);
            pstmt.setInt(3, count);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.out.println("[DB] Error saving mistake: " + e.getMessage());
        }
    }

    /**
     * Get user statistics
     */
    public Map<String, Object> getUserStats(int userId) {
        Map<String, Object> stats = new HashMap<>();
        String sql = "SELECT COUNT(*) as total_sessions, " +
                "SUM(total_words) as total_words, " +
                "AVG(accuracy_percent) as avg_accuracy, " +
                "AVG(wpm) as avg_wpm, " +
                "MAX(wpm) as max_wpm " +
                "FROM sessions WHERE user_id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, userId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    stats.put("total_sessions", rs.getInt("total_sessions"));
                    stats.put("total_words", rs.getInt("total_words"));
                    stats.put("avg_accuracy", rs.getDouble("avg_accuracy"));
                    stats.put("avg_wpm", rs.getDouble("avg_wpm"));
                    stats.put("max_wpm", rs.getDouble("max_wpm"));
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error getting user stats: " + e.getMessage());
        }
        return stats;
    }

    /**
     * Get session history for a user
     */
    public List<Map<String, Object>> getSessionHistory(int userId, int limit) {
        List<Map<String, Object>> history = new ArrayList<>();
        String sql = "SELECT session_id, session_date, total_words, accuracy_percent, wpm, " +
                "duration_seconds, language FROM sessions WHERE user_id = ? " +
                "ORDER BY session_date DESC LIMIT ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, userId);
            pstmt.setInt(2, limit);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> session = new HashMap<>();
                    session.put("session_id", rs.getInt("session_id"));
                    session.put("date", rs.getString("session_date"));
                    session.put("words", rs.getInt("total_words"));
                    session.put("accuracy", rs.getDouble("accuracy_percent"));
                    session.put("wpm", rs.getDouble("wpm"));
                    session.put("duration", rs.getInt("duration_seconds"));
                    session.put("language", rs.getString("language"));
                    history.add(session);
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error getting session history: " + e.getMessage());
        }
        return history;
    }

    /**
     * Get top mistakes for a session
     */
    public List<Map<String, Object>> getSessionMistakes(int sessionId) {
        List<Map<String, Object>> mistakes = new ArrayList<>();
        String sql = "SELECT word, count FROM mistakes WHERE session_id = ? ORDER BY count DESC";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, sessionId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> mistake = new HashMap<>();
                    mistake.put("word", rs.getString("word"));
                    mistake.put("count", rs.getInt("count"));
                    mistakes.add(mistake);
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error getting mistakes: " + e.getMessage());
        }
        return mistakes;
    }

    /**
     * Update user theme preference
     */
    public void updateThemePreference(int userId, String theme) {
        String sql = "UPDATE users SET theme_preference = ? WHERE user_id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, theme);
            pstmt.setInt(2, userId);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            System.out.println("[DB] Error updating theme: " + e.getMessage());
        }
    }

    /**
     * Get user theme preference
     */
    public String getThemePreference(int userId) {
        String sql = "SELECT theme_preference FROM users WHERE user_id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, userId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("theme_preference");
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error getting theme: " + e.getMessage());
        }
        return "dark";
    }

    /**
     * Close database connection
     */
    public void close() {
        try {
            if (conn != null && !conn.isClosed()) {
                conn.close();
                System.out.println("[DB] Database connection closed.");
            }
        } catch (SQLException e) {
            System.out.println("[DB] Error closing connection: " + e.getMessage());
        }
    }
}
