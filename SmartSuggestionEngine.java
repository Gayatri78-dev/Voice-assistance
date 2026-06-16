import java.util.*;
import java.text.Normalizer;
import java.util.stream.Collectors;

/**
 * SmartSuggestionEngine - Advanced word suggestions for blind users
 * Like Google search suggestions but for typing practice
 */
public class SmartSuggestionEngine {
    private static String normalizeWord(String word) {
        if (word == null) return "";
        return Normalizer.normalize(word.trim(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }
    
    public static class SuggestionResult {
        public String word;
        public int distance;
        public double confidence;
        public String reason;
        
        SuggestionResult(String word, int distance, double confidence, String reason) {
            this.word = word;
            this.distance = distance;
            this.confidence = confidence;
            this.reason = reason;
        }
        
        @Override
        public String toString() {
            return word + " (confidence: " + String.format("%.0f", confidence * 100) + "%)";
        }
    }
    
    /**
     * Get top N suggestions for a typed word
     * @param typedWord The word user typed (may be wrong)
     * @param dictionary Available words in current language
     * @param topN Number of suggestions to return (usually 3-5)
     * @return List of suggestions sorted by confidence
     */
    public static List<SuggestionResult> getSuggestions(
            String typedWord, 
            Set<String> dictionary, 
            int topN) {
        
        if (typedWord == null || typedWord.isEmpty() || dictionary == null) {
            return new ArrayList<>();
        }
        
        String typed = normalizeWord(typedWord);
        List<SuggestionResult> suggestions = new ArrayList<>();
        
        // Calculate scores for all dictionary words
        for (String dictWord : dictionary) {
            int distance = levenshteinDistance(typed, dictWord);
            double confidence = calculateConfidence(typed, dictWord, distance);
            String reason;
            if (!typed.isEmpty() && dictWord.startsWith(typed)) {
                reason = "starts with '" + typedWord + "'";
            } else {
                reason = getReason(distance, typed.length());
            }
            
            suggestions.add(new SuggestionResult(dictWord, distance, confidence, reason));
        }
        
        // Sort by confidence (highest first)
        suggestions.sort((a, b) -> Double.compare(b.confidence, a.confidence));
        
        // Return top N
        return suggestions.stream()
            .filter(s -> s.confidence > 0.3)  // Minimum 30% confidence
            .limit(topN)
            .collect(Collectors.toList());
    }
    
    /**
     * Calculate confidence score (0.0 to 1.0)
     * Based on: prefix matching, distance, length similarity, phonetic match
     */
    private static double calculateConfidence(String typed, String dictWord, int distance) {
        if (typed == null || dictWord == null) return 0.0;
        
        // Google-like prefix match gets higher priority
        if (!typed.isEmpty() && dictWord.startsWith(typed)) {
            double lengthDiff = dictWord.length() - typed.length();
            double confidence = 1.0 - (lengthDiff * 0.05); // Slightly penalize much longer words
            return Math.min(1.0, Math.max(0.35, confidence)); // At least 35% confidence so it's not filtered out
        }
        
        double lengthDiff = Math.abs(typed.length() - dictWord.length());
        double distancePenalty = distance * 0.15;  // Each difference = -15%
        
        // Base confidence
        double confidence = 1.0 - distancePenalty;
        
        // Length bonus if similar
        if (lengthDiff <= 1) {
            confidence += 0.1;
        }
        
        // Bonus if starts with same letter
        if (!typed.isEmpty() && !dictWord.isEmpty() && 
            typed.charAt(0) == dictWord.charAt(0)) {
            confidence += 0.05;
        }
        
        // Bonus if ends with same letter (common pattern)
        if (typed.length() > 2 && dictWord.length() > 2 &&
            typed.charAt(typed.length() - 1) == dictWord.charAt(dictWord.length() - 1)) {
            confidence += 0.05;
        }
        
        return Math.min(1.0, Math.max(0.0, confidence));
    }
    
    /**
     * Get reason why word is suggested
     */
    private static String getReason(int distance, int typedLength) {
        if (distance == 0) return "exact match";
        if (distance == 1) return "one letter difference";
        if (distance == 2) return "two letter difference";
        if (distance <= typedLength / 2) return "similar spelling";
        return "possible match";
    }
    
    /**
     * Levenshtein Distance - edit distance between two words
     * Measures how different two words are
     */
    static int levenshteinDistance(String a, String b) {
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        
        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;
        
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = (a.charAt(i - 1) == b.charAt(j - 1)) ? 0 : 1;
                dp[i][j] = Math.min(
                    Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                );
            }
        }
        
        return dp[a.length()][b.length()];
    }
    
    /**
     * Generate voice announcement for suggestions
     */
    public static String generateVoiceAnnouncement(String typedWord, List<SuggestionResult> suggestions) {
        if (suggestions.isEmpty()) {
            return "No suggestions found for '" + typedWord + "'. Unknown word.";
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("Did you mean? ");
        
        // First suggestion
        sb.append("Press 1 for: ").append(suggestions.get(0).word);
        
        // Additional suggestions
        for (int i = 1; i < suggestions.size(); i++) {
            sb.append(". Press ").append(i + 1).append(" for: ").append(suggestions.get(i).word);
        }
        
        sb.append(". Or press 0 to skip.");
        return sb.toString();
    }
    
    /**
     * Generate visual suggestion display for sighted users
     */
    public static String generateVisualSuggestions(List<SuggestionResult> suggestions) {
        if (suggestions.isEmpty()) {
            return "No suggestions available.";
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("Did you mean?\n");
        
        for (int i = 0; i < suggestions.size(); i++) {
            SuggestionResult s = suggestions.get(i);
            sb.append(String.format("%d. %s (%.0f%%) - %s\n", 
                i + 1, s.word, s.confidence * 100, s.reason));
        }
        
        sb.append("0. Skip / Keep as is");
        return sb.toString();
    }
    
    /**
     * Check if word is in dictionary
     */
    public static boolean isInDictionary(String word, Set<String> dictionary) {
        return dictionary.contains(normalizeWord(word));
    }
    
    /**
     * Get dictionary coverage percentage
     */
    public static double getDictionaryCoverage(List<String> allWords, Set<String> dictionary) {
        if (allWords.isEmpty()) return 0;
        
        long covered = allWords.stream()
            .filter(word -> isInDictionary(word, dictionary))
            .count();
        
        return (covered * 100.0) / allWords.size();
    }
    
    /**
     * Analyze words that are frequently unknown
     */
    public static Map<String, Integer> analyzeUnknownWords(
            List<String> typedWords, 
            Set<String> dictionary) {
        
        Map<String, Integer> unknownWords = new HashMap<>();
        
        for (String word : typedWords) {
            if (!isInDictionary(word, dictionary)) {
                unknownWords.put(word, unknownWords.getOrDefault(word, 0) + 1);
            }
        }
        
        // Sort by frequency
        return unknownWords.entrySet().stream()
            .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
            .collect(Collectors.toMap(
                Map.Entry::getKey,
                Map.Entry::getValue,
                (e1, e2) -> e1,
                LinkedHashMap::new
            ));
    }
}
