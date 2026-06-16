import java.util.*;
import java.io.*;
import java.text.Normalizer;
import java.util.stream.Collectors;

/**
 * WeakWordManager - Tracks and manages weak words for accessibility
 * Weak Words = Words typed wrong 3+ times
 * 
 * Features:
 * - Track mistakes per word
 * - Identify weak words automatically
 * - Generate weak word practice sessions
 * - Provide special voice guidance
 */
public class WeakWordManager {
    private Map<String, Integer> mistakeCount = new HashMap<>();
    private static final int WEAK_THRESHOLD = 3;  // 3+ mistakes = weak
    private static final String WEAK_WORDS_FILE = "weak_words_tracker.txt";
    
    /**
     * Constructor - Load existing weak words from file
     */
    public WeakWordManager() {
        loadWeakWordsFromFile();
    }

    private String normalizeWord(String word) {
        if (word == null) return "";
        return Normalizer.normalize(word.trim(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }
    
    /**
     * Record a mistake for a word
     * @param word The word that was typed incorrectly
     */
    public void recordMistake(String word) {
        if (word == null || word.trim().isEmpty()) return;
        
        String normalized = normalizeWord(word);
        if (normalized.isEmpty()) return;
        mistakeCount.put(normalized, mistakeCount.getOrDefault(normalized, 0) + 1);
        saveWeakWordsToFile();
    }
    
    /**
     * Record multiple mistakes (from stats summary)
     * @param mistakes Map of word -> count
     */
    public void recordMistakes(Map<String, Integer> mistakes) {
        if (mistakes == null) return;
        
        for (Map.Entry<String, Integer> entry : mistakes.entrySet()) {
            String word = normalizeWord(entry.getKey());
            if (word.isEmpty()) continue;
            int count = entry.getValue();
            mistakeCount.put(word, mistakeCount.getOrDefault(word, 0) + count);
        }
        saveWeakWordsToFile();
    }
    
    /**
     * Get all weak words (3+ mistakes)
     * @return List of weak words sorted by mistake count (descending)
     */
    public List<String> getWeakWords() {
        return mistakeCount.entrySet().stream()
            .filter(e -> e.getValue() >= WEAK_THRESHOLD)
            .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
            .map(Map.Entry::getKey)
            .collect(Collectors.toList());
    }
    
    /**
     * Get weak words with their mistake counts
     * @return Map of word -> mistake count
     */
    public Map<String, Integer> getWeakWordsWithCounts() {
        Map<String, Integer> result = new LinkedHashMap<>();
        mistakeCount.entrySet().stream()
            .filter(e -> e.getValue() >= WEAK_THRESHOLD)
            .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
            .forEach(e -> result.put(e.getKey(), e.getValue()));
        return result;
    }

    /**
     * Get every tracked mistake, including words below the weak threshold.
     */
    public Map<String, Integer> getAllMistakesWithCounts() {
        Map<String, Integer> result = new LinkedHashMap<>();
        mistakeCount.entrySet().stream()
            .filter(e -> e.getValue() > 0)
            .sorted((a, b) -> {
                int countCompare = b.getValue().compareTo(a.getValue());
                if (countCompare != 0) return countCompare;
                return a.getKey().compareTo(b.getKey());
            })
            .forEach(e -> result.put(e.getKey(), e.getValue()));
        return result;
    }
    
    /**
     * Get total number of weak words
     */
    public int getWeakWordCount() {
        return (int) mistakeCount.values().stream()
            .filter(count -> count >= WEAK_THRESHOLD)
            .count();
    }
    
    /**
     * Get mistake count for a specific word
     */
    public int getMistakeCount(String word) {
        return mistakeCount.getOrDefault(normalizeWord(word), 0);
    }
    
    /**
     * Check if a word is weak (3+ mistakes)
     */
    public boolean isWeakWord(String word) {
        return getMistakeCount(word) >= WEAK_THRESHOLD;
    }
    
    /**
     * Generate audio guidance for a weak word
     * Example: "Be careful! 'necessary' is a weak word. 
     *          You typed it wrong 8 times. N-E-C-E-S-S-A-R-Y"
     */
    public String getWeakWordGuidance(String word) {
        if (!isWeakWord(word)) return "";
        
        int mistakes = getMistakeCount(word);
        String spelling = String.join("-", word.split(""));
        
        return String.format(
            "Warning! '%s' is your weak word. You made %d mistakes. " +
            "Correct spelling: %s. Remember it carefully.",
            word, mistakes, spelling
        );
    }
    
    /**
     * Get all mistakes summary as formatted string
     */
    public String getMistakesSummary() {
        Map<String, Integer> weak = getWeakWordsWithCounts();
        
        if (weak.isEmpty()) {
            return "Great! No weak words yet. Keep practicing!";
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("Weak Words Summary:\n\n");
        
        int count = 0;
        for (Map.Entry<String, Integer> entry : weak.entrySet()) {
            count++;
            sb.append(String.format("%d. '%s' - %d mistakes\n", 
                count, entry.getKey(), entry.getValue()));
        }
        
        sb.append("\nPractice these words to improve your accuracy!");
        return sb.toString();
    }
    
    /**
     * Get voice summary for accessibility
     */
    public String getVoiceSummary() {
        Map<String, Integer> weak = getWeakWordsWithCounts();
        Map<String, Integer> allMistakes = getAllMistakesWithCounts();
        
        if (weak.isEmpty()) {
            if (!allMistakes.isEmpty()) {
                int totalMistakes = allMistakes.values().stream().mapToInt(Integer::intValue).sum();
                return "You have " + totalMistakes + " mistakes tracked, but no weak words yet. "
                    + "A word becomes weak after " + WEAK_THRESHOLD + " mistakes.";
            }
            return "You have no weak words. Excellent practice!";
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("Your weak words are: ");
        
        List<String> words = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : weak.entrySet()) {
            words.add(entry.getKey() + " with " + entry.getValue() + " mistakes");
        }
        
        sb.append(String.join(", and ", words));
        sb.append(". Focus on practicing these to improve.");
        
        return sb.toString();
    }
    
    /**
     * Generate weak word practice session words
     * @param wordList Full dictionary of available words
     * @param sessionSize Number of words to include
     * @return List of weak words mixed with similar difficulty words
     */
    public List<String> generateWeakWordSession(List<String> wordList, int sessionSize) {
        List<String> weakWords = getWeakWords();
        List<String> session = new ArrayList<>();
        
        if (weakWords.isEmpty()) {
            return new ArrayList<>();
        }
        
        // Add all weak words first
        session.addAll(weakWords);
        
        // Add similar-difficulty words to reach sessionSize
        if (session.size() < sessionSize && wordList != null) {
            Set<String> weakSet = new HashSet<>(weakWords);
            int avgLength = (int) weakWords.stream()
                .mapToInt(String::length)
                .average()
                .orElse(7);
            
            for (String word : wordList) {
                if (session.size() >= sessionSize) break;
                String normalized = normalizeWord(word);
                if (!weakSet.contains(normalized)) {
                    // Add similar length words
                    if (Math.abs(normalized.length() - avgLength) <= 2) {
                        session.add(normalized);
                    }
                }
            }
        }
        
        // Shuffle for variety
        Collections.shuffle(session);
        return session;
    }
    
    /**
     * Save weak words to persistent file
     */
    public void saveWeakWordsToFile() {
        try (PrintWriter writer = new PrintWriter(new FileWriter(WEAK_WORDS_FILE))) {
            for (Map.Entry<String, Integer> entry : mistakeCount.entrySet()) {
                if (entry.getValue() > 0) {
                    writer.println(entry.getKey() + ":" + entry.getValue());
                }
            }
        } catch (IOException e) {
            System.err.println("Error saving weak words: " + e.getMessage());
        }
    }
    
    /**
     * Load weak words from persistent file
     */
    private void loadWeakWordsFromFile() {
        File file = new File(WEAK_WORDS_FILE);
        if (!file.exists()) return;
        
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(":");
                if (parts.length == 2) {
                    try {
                        String word = parts[0].trim();
                        int count = Integer.parseInt(parts[1].trim());
                        mistakeCount.put(word, count);
                    } catch (NumberFormatException e) {
                        // Skip malformed lines
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Error loading weak words: " + e.getMessage());
        }
    }
    
    /**
     * Clear all weak words data
     */
    public void reset() {
        mistakeCount.clear();
    }
    
    /**
     * Get detailed report for accessibility
     */
    public String getDetailedReport() {
        Map<String, Integer> weak = getWeakWordsWithCounts();
        Map<String, Integer> allMistakes = getAllMistakesWithCounts();
        
        if (allMistakes.isEmpty()) {
            return "No mistakes tracked yet.\n\nA word becomes weak after "
                + WEAK_THRESHOLD + " mistakes.";
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("=== WEAK WORDS DETAILED REPORT ===\n\n");
        sb.append("Total weak words: ").append(weak.size()).append("\n\n");
        
        int totalMistakes = allMistakes.values().stream().mapToInt(Integer::intValue).sum();
        sb.append("Total mistakes: ").append(totalMistakes).append("\n\n");
        sb.append("Weak word threshold: ").append(WEAK_THRESHOLD).append(" mistakes\n\n");
        
        if (weak.isEmpty()) {
            sb.append("No word has reached the weak-word threshold yet.\n\n");
        } else {
            sb.append("Words to focus on:\n");
            int rank = 1;
            for (Map.Entry<String, Integer> entry : weak.entrySet()) {
                double percentage = (entry.getValue() * 100.0) / totalMistakes;
                sb.append(String.format("%d. %s (%d mistakes, %.1f%%)\n",
                    rank++, entry.getKey(), entry.getValue(), percentage));
            }
            sb.append("\n");
        }

        sb.append("All tracked mistakes:\n");
        int rank = 1;
        for (Map.Entry<String, Integer> entry : allMistakes.entrySet()) {
            String status = entry.getValue() >= WEAK_THRESHOLD ? "weak" : "not weak yet";
            sb.append(String.format("%d. %s - %d mistakes (%s)\n",
                rank++, entry.getKey(), entry.getValue(), status));
        }
        
        return sb.toString();
    }
}
