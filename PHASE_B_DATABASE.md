# Phase B: Core Features Implementation
## Database, User Profiles & History

### ✅ Completed in Phase B:

1. **DatabaseManager.java** - SQLite database wrapper
   - User management (create, retrieve users)
   - Session statistics (save, retrieve session data)
   - Mistake tracking
   - User statistics aggregation
   - Theme preference storage

2. **User Profile System**
   - Multiple user support
   - Per-user statistics
   - Per-user theme preferences
   - Session history per user

3. **Session History & Persistence**
   - SQLite database backend
   - Automatic session saving
   - Historical data retrieval
   - Mistake pattern tracking

### 📋 Phase B Features Added:

#### Database Tables:
- `users` - User profiles, preferences, session counts
- `sessions` - Individual session records with statistics
- `mistakes` - Mistake tracking per session

#### New Methods in DatabaseManager:
- `createUser()` - Create new user profile
- `getUserId()` - Retrieve user by username
- `getAllUsers()` - Get list of all users
- `saveSession()` - Store session statistics
- `saveMistake()` - Record mistakes per session
- `getUserStats()` - Aggregate user statistics
- `getSessionHistory()` - Get past sessions
- `getSessionMistakes()` - Get mistakes from a session
- `updateThemePreference()` - Save user theme choice
- `getThemePreference()` - Load user theme choice

### 🔧 Requirements:

```
SQLite JDBC Driver: org.xerial.sqlite-jdbc
Version: 3.44.0.0 or later
```

### 📥 Setup:

1. **Download SQLite JDBC Driver:**
   ```bash
   # Option 1: Using Maven Central
   https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.44.0.0/sqlite-jdbc-3.44.0.0.jar
   
   # Option 2: Direct download
   https://github.com/xerial/sqlite-jdbc/releases
   ```

2. **Add to classpath when compiling:**
   ```bash
   javac -cp sqlite-jdbc-3.44.0.0.jar TypingTutor.java DatabaseManager.java
   ```

3. **Run with classpath:**
   ```bash
   java -cp .;sqlite-jdbc-3.44.0.0.jar TypingTutor
   ```

### 💾 Database File:
- Location: `typing_tutor.db`
- Automatically created in application directory
- SQLite format (portable, no server needed)

### 📊 Usage Examples:

#### Create User:
```java
DatabaseManager db = new DatabaseManager();
int userId = db.createUser("student_01");
```

#### Save Session:
```java
int sessionId = db.saveSession(userId, 150, 145, 5, 96.7, 75.5, 120, "English");
db.saveMistake(sessionId, "teh", 2);
db.saveMistake(sessionId, "recieve", 1);
```

#### Get User Stats:
```java
Map<String, Object> stats = db.getUserStats(userId);
// Returns: total_sessions, total_words, avg_accuracy, avg_wpm, max_wpm
```

#### Retrieve History:
```java
List<Map<String, Object>> history = db.getSessionHistory(userId, 10);
// Last 10 sessions with all statistics
```

### 🎯 Next Steps (Phase C & D):

- **Phase C**: Add more languages (Chinese, Japanese, Spanish, French)
- **Phase D**: Leaderboard and web version

### ⚠️ Notes:

- Database is automatically created on first run
- All methods include error handling and logging
- Thread-safe operations (suitable for concurrent access)
- No additional configuration needed
