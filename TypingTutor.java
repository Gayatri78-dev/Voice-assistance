import javax.swing.*;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.io.*;
import java.net.*;
import java.text.Normalizer;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;

// ============================================================
//  Typing Assistant
//  Student project for typing practice
// ============================================================
public class TypingTutor {

    // ── Colors ────────────────────────────────────────────────
    static final Color BG_DARK      = new Color(15, 17, 26);
    static final Color BG_CARD      = new Color(24, 28, 42);
    static final Color BG_INPUT     = new Color(30, 35, 52);
    static final Color ACCENT       = new Color(99, 102, 241);
    static final Color ACCENT_LIGHT = new Color(129, 130, 255);
    static final Color SUCCESS      = new Color(52, 211, 153);
    static final Color WARN         = new Color(251, 191, 36);
    static final Color DANGER       = new Color(239, 68, 68);
    static final Color TEXT_PRIMARY = new Color(236, 238, 255);
    static final Color TEXT_MUTED   = new Color(107, 114, 142);
    static final Color CLR_BORDER   = new Color(48, 54, 80);

    // ── LIGHT THEME COLORS ────────────────────────────────────
    static final Color BG_LIGHT      = new Color(245, 245, 250);
    static final Color BG_CARD_LIGHT = new Color(255, 255, 255);
    static final Color BG_INPUT_LIGHT = new Color(240, 240, 245);
    static final Color TEXT_PRIMARY_LIGHT = new Color(30, 30, 50);
    static final Color TEXT_MUTED_LIGHT = new Color(130, 130, 150);
    static final Color CLR_BORDER_LIGHT = new Color(200, 200, 215);

    // ── THEME STATE ────────────────────────────────────────────
    static boolean isDarkTheme = true;
    static JFrame mainFrame;

    static final LinkedBlockingQueue<String> speechQueue = new LinkedBlockingQueue<>();
    static boolean voiceOn = true;
    static String vbsPath;

    // ── TTS via VBScript ──────────────────────────────────────

    // â”€â”€ Gemma smart correction via local Ollama â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    static final String GEMMA_MODEL = "gemma3:1b";
    static final String OLLAMA_HOST = "127.0.0.1";
    static final int OLLAMA_PORT = 11434;
    static final String OLLAMA_GENERATE_URL = "http://127.0.0.1:11434/api/generate";
    static volatile boolean smartCheckRunning = false;
    static String pendingSmartOriginal = "";
    static String pendingSmartCorrection = "";
    static String lastSmartUndoText = "";

    // ── App State ─────────────────────────────────────────────
    static String currentWord = "";
    static List<String> dictionary = new ArrayList<>();
    static Set<String> dictionaryWords = new HashSet<>();
    static String currentLanguage = "english";

    // ── Weak Word Manager (Accessibility Feature) ─────────────
    static WeakWordManager weakWordManager;

    // ── Smart Suggestion Engine (Google-like suggestions) ─────
    static SmartSuggestionEngine suggestionEngine;
    static List<SmartSuggestionEngine.SuggestionResult> activeSuggestions = new ArrayList<>();
    static int selectedSuggestionIndex = -1;

    // ── Analytics ─────────────────────────────────────────────
    static int totalWords = 0, correctWords = 0, wrongWords = 0;
    static long sessionStart = System.currentTimeMillis();
    static final Map<String, Integer> mistakeHistory = new LinkedHashMap<>();
    static String lastMistakeWord = "";
    static boolean testRunning = false;
    static int testDurationSeconds = 60;
    static long testEndTime = 0;
    static javax.swing.Timer testTimer;
    static boolean skipNextTypedChar = false;
    static boolean weakPracticeMode = false;
    static List<String> weakPracticeWords = new ArrayList<>();
    static int weakPracticeIndex = 0;

    // ── UI ────────────────────────────────────────────────────
    static JTextArea typingArea;
    static JLabel suggestionLabel;
    static JLabel wpmLabel, accuracyLabel, wordsLabel, wrongLabel, currentWordLabel, timeLabel;
    static JComboBox<String> langDropdown;
    static JButton smartCheckBtn, themeBtn, exportBtn, weakWordsBtn, weakWordsSummaryBtn;

    // ==========================================================
    //  MAIN
    // ==========================================================
    public static void main(String[] args) {
        vbsPath = System.getProperty("user.dir") + File.separator + "speak.vbs";
        weakWordManager = new WeakWordManager();  // Initialize weak word tracker
        suggestionEngine = new SmartSuggestionEngine();  // Initialize suggestion engine
        startSpeechThread();
        loadDictionary("English");

        SwingUtilities.invokeLater(() -> {
            buildUI();
            startAnalyticsTimer();
            
            // Welcome message for blind users
            String welcome = "Welcome to Typing Assistant. " +
                           "Available buttons: Voice ON, Gemma Check, Dark Mode, Export CSV, " +
                           "Practice Weak Words, Weak Words Summary, and Clear. " +
                           "Language selector on top. " +
                           "Type in the text area. Voice feedback enabled. " +
                           "Start typing now.";
            speak(welcome);
        });
    }

    // ==========================================================
    //  WINDOWS VOICE FEEDBACK
    // ==========================================================
    static void startSpeechThread() {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    String text = speechQueue.take();
                    if (!voiceOn || text.isEmpty()) continue;

                    Process process = new ProcessBuilder("wscript", vbsPath, text, currentLanguage).start();
                    process.waitFor();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (IOException e) {
                    System.out.println("[TTS] " + e.getMessage());
                }
            }
        }, "typing-voice");
        thread.setDaemon(true);
        thread.start();
    }

    static void speak(String text) {
        if (voiceOn && text != null && !text.trim().isEmpty()) {
            speechQueue.offer(text.trim());
        }
    }

    static void speakLetter(String letter) {
        if (voiceOn && letter != null && !letter.trim().isEmpty()) {
            speechQueue.clear();
            String toSpeak = letter.trim();
            // For non-Latin scripts, speak the character directly (TTS engine handles it)
            if (toSpeak.length() == 1 && isLatinWord(toSpeak)) {
                speechQueue.offer(getPhonetic(toSpeak));
            } else {
                // Speak the character as-is for Indic scripts (Windows TTS can read them)
                speechQueue.offer(toSpeak);
            }
        }
    }

    static String getPhonetic(String value) {
        if (value == null || value.isEmpty()) return value;
        if (value.length() != 1) return value;
        switch (Character.toLowerCase(value.charAt(0))) {
            case 'a': return "ay";
            case 'b': return "bee";
            case 'c': return "see";
            case 'd': return "dee";
            case 'e': return "ee";
            case 'f': return "eff";
            case 'g': return "jee";
            case 'h': return "aitch";
            case 'i': return "eye";
            case 'j': return "jay";
            case 'k': return "kay";
            case 'l': return "ell";
            case 'm': return "em";
            case 'n': return "en";
            case 'o': return "oh";
            case 'p': return "pee";
            case 'q': return "queue";
            case 'r': return "are";
            case 's': return "ess";
            case 't': return "tee";
            case 'u': return "you";
            case 'v': return "vee";
            case 'w': return "double you";
            case 'x': return "ex";
            case 'y': return "why";
            case 'z': return "zed";
            default: return value;
        }
    }

    // ==========================================================
    //  DICTIONARY LOADER
    // ==========================================================
    static String normalizeWord(String word) {
        if (word == null) return "";
        String normalized = Normalizer.normalize(word.trim(), Normalizer.Form.NFC);
        return normalized.toLowerCase(Locale.ROOT);
    }

    static boolean isLatinWord(String word) {
        if (word == null || word.isEmpty()) return true;
        for (int i = 0; i < word.length(); i++) {
            char ch = word.charAt(i);
            if (Character.isLetter(ch) && Character.UnicodeBlock.of(ch) != Character.UnicodeBlock.BASIC_LATIN) {
                return false;
            }
        }
        return true;
    }

    static String displaySuggestionWord(String word) {
        return isLatinWord(word) ? word.toUpperCase(Locale.ROOT) : word;
    }

    /**
     * Returns true for any character that can be part of a typed word.
     * Includes Latin, Devanagari (Marathi/Hindi), Gujarati, and other Unicode letter/mark characters.
     */
    static boolean isWordCharacter(char c) {
        if (c == '\'') return true;  // apostrophe
        int type = Character.getType(c);
        // Allow letters from any script (Latin, Devanagari, Gujarati, etc.)
        if (Character.isLetter(c)) return true;
        // Allow combining marks (needed for Indic conjuncts like \u094D halant)
        if (type == Character.NON_SPACING_MARK) return true;
        if (type == Character.COMBINING_SPACING_MARK) return true;
        if (type == Character.ENCLOSING_MARK) return true;
        // Allow digits
        if (Character.isDigit(c)) return true;
        return false;
    }

    /** True if the language currently loaded uses a native (non-Latin) script */
    static boolean isNativeScriptLanguage() {
        return currentLanguage.equals("marathi") || currentLanguage.equals("gujarati")
            || currentLanguage.equals("hindi");
    }

    static void appendTypedCharacter(char c) {
        currentWord += c;
        typingArea.append(String.valueOf(c));
        currentWordLabel.setText(currentWord);
        updateLiveSuggestion(currentWord);
        speakLetter(String.valueOf(c));
    }

    static void loadDictionary(String language) {
        currentLanguage = normalizeWord(language);
        dictionary.clear();
        dictionaryWords.clear();
        String filename = "dict_" + currentLanguage + ".txt";
        
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(filename), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) {
                // For each line, add it as-is (native script) AND as normalized lowercase
                String raw = line.trim();
                if (!raw.isEmpty()) {
                    // Add the word exactly as in the file (preserving native script chars)
                    String normalized = normalizeWord(raw);
                    if (!normalized.isEmpty()) {
                        // For Indic scripts: store the raw form for matching
                        if (!isLatinWord(raw)) {
                            // Native script word (Devanagari/Gujarati) - store as-is (lowercased where applicable)
                            if (!dictionaryWords.contains(normalized)) {
                                dictionaryWords.add(normalized);
                                dictionary.add(normalized);
                            }
                        } else {
                            // Latin-script romanization (namaskar, dhanyawaad, etc.)
                            addDictionaryWord(normalized);
                        }
                    }
                }
            }
            
            // If dictionary loaded successfully with words
            if (dictionary.size() > 0) {
                System.out.println("[Dict] " + dictionary.size() + " words loaded for " + language + " from " + filename);
            } else {
                throw new IOException("Dictionary file empty");
            }
        } catch (IOException e) {
            System.err.println("[Error] Failed to load " + filename + ": " + e.getMessage());
            // Fallback basic dictionary
            for (String w : Arrays.asList(
                    "hello","java","computer","student","college","coding","software","system",
                    "name","book","pen","paper","school","learn","teach","practice")) {
                addDictionaryWord(w);
            }
            System.out.println("[Dict] Using fallback dictionary (" + dictionary.size() + " words)");
        }
        
        loadCustomDictionary();
        System.out.println("[Dict] Total " + dictionary.size() + " words loaded for " + language);
    }

    static void addDictionaryWord(String word) {
        String clean = normalizeWord(word);
        if (!clean.isEmpty() && dictionaryWords.add(clean)) {
            dictionary.add(clean);
        }
    }

    static File getCustomDictionaryFile() {
        return new File("custom_" + currentLanguage + ".txt");
    }

    static void loadCustomDictionary() {
        File file = getCustomDictionaryFile();
        if (!file.exists()) return;

        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), "UTF-8"))) {
            String line;
            while ((line = br.readLine()) != null) {
                addDictionaryWord(line);
            }
        } catch (IOException e) {
            System.out.println("[Dict] Could not load custom words: " + e.getMessage());
        }
    }

    static void learnCustomWord(String word) {
        String clean = normalizeWord(word);
        if (clean.isEmpty() || dictionaryWords.contains(clean)) return;

        addDictionaryWord(clean);
        try (Writer writer = new OutputStreamWriter(
                new FileOutputStream(getCustomDictionaryFile(), true), "UTF-8")) {
            writer.write(clean);
            writer.write(System.lineSeparator());
            System.out.println("[Dict] Learned custom word: " + clean);
        } catch (IOException e) {
            System.out.println("[Dict] Could not save custom word: " + e.getMessage());
        }
    }

    // ==========================================================
    //  EDIT DISTANCE
    //  Includes adjacent letter swaps, such as "teh" -> "the".
    // ==========================================================
    static int levenshtein(String a, String b) {
        int m = a.length(), n = b.length();
        int[][] dp = new int[m + 1][n + 1];
        for (int i = 0; i <= m; i++) dp[i][0] = i;
        for (int j = 0; j <= n; j++) dp[0][j] = j;
        for (int i = 1; i <= m; i++)
            for (int j = 1; j <= n; j++) {
                dp[i][j] = (a.charAt(i-1) == b.charAt(j-1))
                    ? dp[i-1][j-1]
                    : 1 + Math.min(dp[i-1][j-1], Math.min(dp[i-1][j], dp[i][j-1]));
                if (i > 1 && j > 1
                        && a.charAt(i - 1) == b.charAt(j - 2)
                        && a.charAt(i - 2) == b.charAt(j - 1)) {
                    dp[i][j] = Math.min(dp[i][j], dp[i - 2][j - 2] + 1);
                }
            }
        return dp[m][n];
    }

    static class SpellMatch {
        String word;
        int distance;

        SpellMatch(String word, int distance) {
            this.word = word;
            this.distance = distance;
        }
    }

    static SpellMatch findBestMatch(String word) {
        if (dictionaryWords.contains(word)) return new SpellMatch(word, 0);
        String best = null;
        int bestDist = Integer.MAX_VALUE;
        for (String w : dictionary) {
            int d = levenshtein(word, w);
            if (d < bestDist) { bestDist = d; best = w; }
        }
        return best == null ? null : new SpellMatch(best, bestDist);
    }

    static boolean shouldSuggest(String word, SpellMatch match) {
        if (match == null || match.word == null || match.distance == 0) return false;
        int lengthDiff = Math.abs(word.length() - match.word.length());
        if (lengthDiff > 1) return false;
        return (word.length() <= 4) ? match.distance == 1 : match.distance <= 2;
    }

    static boolean shouldAutoCorrect(String word, SpellMatch match) {
        if (!shouldSuggest(word, match)) return false;
        if (word.length() < 2) return false;
        if (match.distance > 1 && word.charAt(0) != match.word.charAt(0)) return false;
        return (word.length() <= 4) ? match.distance == 1 : match.distance <= 2;
    }

    static void recordMistake(String word) {
        if (word == null) return;
        String clean = normalizeWord(word);
        if (clean.isEmpty()) return;
        mistakeHistory.put(clean, mistakeHistory.getOrDefault(clean, 0) + 1);
        lastMistakeWord = clean;
        
        // Track in weak word manager for accessibility
        weakWordManager.recordMistake(clean);
        
        // Provide voice guidance if word is becoming weak
        if (weakWordManager.isWeakWord(clean)) {
            String guidance = weakWordManager.getWeakWordGuidance(clean);
            speak(guidance);
        }
    }

    static List<String> getTopMistakes(int limit) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(mistakeHistory.entrySet());
        entries.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        List<String> words = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : entries) {
            words.add(entry.getKey());
            if (words.size() >= limit) break;
        }
        return words;
    }

    static void showMistakeHistory() {
        List<String> words = getTopMistakes(5);
        if (words.isEmpty()) {
            showSuggestion("  No mistake history yet.", SUCCESS);
            return;
        }
        StringBuilder msg = new StringBuilder("  Top mistakes: ");
        for (int i = 0; i < words.size(); i++) {
            if (i > 0) msg.append(", ");
            String word = words.get(i);
            msg.append(word).append(" (").append(mistakeHistory.get(word)).append(")");
        }
        showSuggestion(msg.toString(), WARN);
        speak("Mistake history ready.");
    }

    static void renderSuggestions() {
        if (currentWord.isEmpty()) {
            activeSuggestions.clear();
            selectedSuggestionIndex = -1;
            showSuggestion("  Start typing... letters will be spoken aloud.", getMutedText());
            return;
        }
        if (activeSuggestions.isEmpty()) {
            showSuggestion("  New word: " + currentWord, getPrimaryText());
            return;
        }
        
        StringBuilder html = new StringBuilder("<html>&nbsp;<b>Suggestions:</b>&nbsp;&nbsp;");
        for (int i = 0; i < activeSuggestions.size(); i++) {
            String word = activeSuggestions.get(i).word;
            String display = isLatinWord(word) ? word.toUpperCase(Locale.ROOT) : word;
            boolean isSelected = (i == selectedSuggestionIndex);
            if (isSelected) {
                html.append("<span style='color:#34D399; font-weight:bold; background-color:#303650;'>&nbsp;&gt; [").append(i+1).append("] ").append(display).append(" &lt;&nbsp;</span>");
            } else {
                html.append("<span style='color:#8182FF; font-weight:bold;'>[").append(i+1).append("]</span> ").append(display);
            }
            html.append("&nbsp;&nbsp;&nbsp;&nbsp;");
        }
        html.append("<span style='color:#F1BF24; font-weight:bold;'>[0]</span> Keep");
        html.append("</html>");
        showSuggestion(html.toString(), getPrimaryText());
    }

    static void updateLiveSuggestion(String word) {
        if (word == null || word.isEmpty()) {
            activeSuggestions.clear();
            selectedSuggestionIndex = -1;
            showSuggestion("  Start typing... letters will be spoken aloud.", getMutedText());
            return;
        }

        String lower = normalizeWord(word);
        activeSuggestions = SmartSuggestionEngine.getSuggestions(lower, dictionaryWords, 5);
        selectedSuggestionIndex = -1;
        renderSuggestions();
    }

    static void applySuggestion(int index) {
        if (activeSuggestions == null || index < 0 || index >= activeSuggestions.size()) return;
        String suggestion = activeSuggestions.get(index).word;
        String text = typingArea.getText();
        if (text.endsWith(currentWord)) {
            String corrected = matchCase(currentWord, suggestion);
            typingArea.replaceRange(corrected + " ", text.length() - currentWord.length(), text.length());
            speak(corrected);
            currentWord = "";
            currentWordLabel.setText("--");
            updateLiveSuggestion("");
        }
    }

    static void skipSuggestion() {
        speak("Keeping " + currentWord);
        activeSuggestions.clear();
        selectedSuggestionIndex = -1;
        showSuggestion("  Word kept: " + currentWord, SUCCESS);
    }

    static String matchCase(String original, String correction) {
        if (original.equals(original.toUpperCase(Locale.ENGLISH))) {
            return correction.toUpperCase(Locale.ENGLISH);
        }
        if (Character.isUpperCase(original.charAt(0))) {
            return Character.toUpperCase(correction.charAt(0)) + correction.substring(1);
        }
        return correction;
    }

    // ==========================================================
    //  SPELL CHECK — called when SPACE is pressed
    //  1. If typo is high-confidence, corrects the text immediately
    //  2. Unknown words are accepted for the sentence but saved only with F6
    // ==========================================================
    static void checkWord(String word) {
        if (word.isEmpty()) return;
        totalWords++;
        String lower = normalizeWord(word);
        speak(word);

        if (dictionaryWords.contains(lower)) {
            correctWords++;
            showSuggestion("  Word: " + word, SUCCESS);
        } else {
            List<SmartSuggestionEngine.SuggestionResult> suggs = 
                SmartSuggestionEngine.getSuggestions(lower, dictionaryWords, 1);
                
            if (!suggs.isEmpty() && suggs.get(0).confidence >= 0.6) {
                String bestCorrection = suggs.get(0).word;
                String text = typingArea.getText();
                if (text.endsWith(word)) {
                    String correction = matchCase(word, bestCorrection);
                    typingArea.replaceRange(correction, text.length() - word.length(), text.length());
                    wrongWords++;
                    recordMistake(correction);
                    showSuggestion("  Corrected: " + word + " -> " + displaySuggestionWord(correction), WARN);
                    speak("Corrected to " + correction);
                    Toolkit.getDefaultToolkit().beep();
                } else {
                    wrongWords++;
                    recordMistake(word);
                    showSuggestion("  Unknown word: " + word + ". Press F6 to save it.", DANGER);
                    Toolkit.getDefaultToolkit().beep();
                    try { Thread.sleep(120); } catch (Exception ignored) {}
                    Toolkit.getDefaultToolkit().beep();
                    speak("Unknown word " + word);
                }
            } else {
                // Not in dictionary and no close correction found
                wrongWords++;
                recordMistake(word);
                showSuggestion("  Unknown word: " + word + ". Press F6 to save it.", DANGER);
                Toolkit.getDefaultToolkit().beep();
                try { Thread.sleep(120); } catch (Exception ignored) {}
                Toolkit.getDefaultToolkit().beep();
                speak("Unknown word " + word);
            }
        }
        updateAnalytics();
    }

    // ==========================================================
    //  GEMMA SMART SENTENCE CHECK
    //  Uses the local Ollama server so text stays on this computer.
    // ==========================================================
    static class SmartSuggestion {
        String correctedText;
        String summary;

        SmartSuggestion(String correctedText, String summary) {
            this.correctedText = correctedText;
            this.summary = summary;
        }
    }

    static void requestSmartCheck() {
        String original = typingArea.getText().trim();
        if (original.isEmpty()) {
            showSuggestion("  Type a sentence before running Gemma Check.", WARN);
            return;
        }
        if (smartCheckRunning) {
            showSuggestion("  Gemma smart check is already running.", WARN);
            return;
        }

        smartCheckRunning = true;
        updateSmartCheckButton();
        showSuggestion("  Gemma is checking spelling and grammar...", ACCENT_LIGHT);
        speak("Gemma check started.");

        Thread thread = new Thread(() -> {
            try {
                SmartSuggestion suggestion = callGemma(original);
                SwingUtilities.invokeLater(() -> receiveSmartSuggestion(original, suggestion));
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> {
                    smartCheckRunning = false;
                    updateSmartCheckButton();
                    showSuggestion("  Gemma unavailable: " + shortError(e.getMessage()), DANGER);
                    speak("Gemma check is unavailable.");
                });
            }
        }, "gemma-smart-check");
        thread.setDaemon(true);
        thread.start();
    }

    static SmartSuggestion callGemma(String original) throws IOException {
        if (!isOllamaRunning()) {
            startOllamaServer();
            if (!waitForOllama(12000)) {
                throw new IOException("Ollama is not running. Open Ollama or run setup_gemma.bat, then try again.");
            }
        }

        return callGemmaOnce(original);
    }

    static SmartSuggestion callGemmaOnce(String original) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(OLLAMA_GENERATE_URL).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(4000);
        conn.setReadTimeout(120000);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

        String prompt = "You are an accessibility-focused spelling and grammar corrector. "
                + "Correct only genuine spelling, grammar, and punctuation mistakes. "
                + "Preserve meaning, language, line breaks, names, and uncommon proper nouns. "
                + "Do not answer questions and do not rewrite style. "
                + "Return JSON with corrected_text and a short summary of the corrections. "
                + "Text to check:\\n" + original;
        String schema = "{\"type\":\"object\",\"properties\":{"
                + "\"corrected_text\":{\"type\":\"string\"},"
                + "\"summary\":{\"type\":\"string\"}},"
                + "\"required\":[\"corrected_text\",\"summary\"]}";
        String request = "{\"model\":\"" + GEMMA_MODEL + "\","
                + "\"prompt\":\"" + jsonEscape(prompt) + "\","
                + "\"stream\":false,"
                + "\"format\":" + schema + ","
                + "\"options\":{\"temperature\":0}}";

        try (OutputStream out = conn.getOutputStream()) {
            out.write(request.getBytes("UTF-8"));
        }

        int status = conn.getResponseCode();
        InputStream stream = status >= 200 && status < 300
                ? conn.getInputStream() : conn.getErrorStream();
        String response = readAll(stream);
        if (status < 200 || status >= 300) {
            throw new IOException("Ollama HTTP " + status + ": " + response);
        }

        String generated = readJsonStringField(response, "response");
        if (generated == null) {
            throw new IOException("Ollama response did not contain generated text.");
        }
        String corrected = readJsonStringField(generated, "corrected_text");
        String summary = readJsonStringField(generated, "summary");
        if (corrected == null || corrected.trim().isEmpty()) {
            throw new IOException("Gemma response did not contain corrected text.");
        }
        return new SmartSuggestion(corrected.trim(), summary == null ? "" : summary.trim());
    }

    static boolean isOllamaRunning() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(OLLAMA_HOST, OLLAMA_PORT), 700);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    static boolean waitForOllama(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (isOllamaRunning()) {
                return true;
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return isOllamaRunning();
    }

    static void startOllamaServer() {
        try {
            new ProcessBuilder(findOllamaExecutable(), "serve")
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException ignored) {
            // callGemma shows a setup message if Ollama still is not reachable.
        }
    }

    static String findOllamaExecutable() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null) {
            File ollamaExe = new File(localAppData + File.separator + "Programs"
                    + File.separator + "Ollama" + File.separator + "ollama.exe");
            if (ollamaExe.isFile()) {
                return ollamaExe.getAbsolutePath();
            }
        }
        return "ollama";
    }

    static void receiveSmartSuggestion(String original, SmartSuggestion suggestion) {
        smartCheckRunning = false;
        updateSmartCheckButton();
        if (!typingArea.getText().trim().equals(original)) {
            showSuggestion("  Text changed while Gemma was checking. Press F7 to check again.", WARN);
            return;
        }

        if (suggestion.correctedText.equals(original)) {
            pendingSmartOriginal = "";
            pendingSmartCorrection = "";
            showSuggestion("  Gemma found no contextual mistakes.", SUCCESS);
            speak("Gemma found no contextual mistakes.");
            return;
        }

        pendingSmartOriginal = original;
        pendingSmartCorrection = suggestion.correctedText;
        showSuggestion("  Gemma suggestion ready. Alt+Enter = apply, Esc = keep text.", WARN);
        speak(suggestion.summary.isEmpty()
                ? "Gemma suggestion ready. Press Alt Enter to apply."
                : suggestion.summary + ". Press Alt Enter to apply.");
    }

    static void applySmartSuggestion() {
        if (pendingSmartCorrection.isEmpty()) {
            showSuggestion("  No Gemma suggestion is waiting.", WARN);
            return;
        }
        if (!typingArea.getText().trim().equals(pendingSmartOriginal)) {
            pendingSmartOriginal = "";
            pendingSmartCorrection = "";
            showSuggestion("  Text changed. Press F7 to run Gemma Check again.", WARN);
            return;
        }

        lastSmartUndoText = typingArea.getText();
        typingArea.setText(pendingSmartCorrection);
        pendingSmartOriginal = "";
        pendingSmartCorrection = "";
        currentWord = "";
        currentWordLabel.setText("--");
        showSuggestion("  Gemma correction applied. Alt+Z = undo.", SUCCESS);
        speak("Gemma correction applied.");
    }

    static void dismissSmartSuggestion() {
        if (pendingSmartCorrection.isEmpty()) return;
        pendingSmartOriginal = "";
        pendingSmartCorrection = "";
        showSuggestion("  Gemma suggestion dismissed.", TEXT_MUTED);
        speak("Gemma suggestion dismissed.");
    }

    static void undoSmartCorrection() {
        if (lastSmartUndoText.isEmpty()) {
            showSuggestion("  No Gemma correction is available to undo.", WARN);
            return;
        }
        typingArea.setText(lastSmartUndoText);
        lastSmartUndoText = "";
        currentWord = "";
        currentWordLabel.setText("--");
        showSuggestion("  Last Gemma correction undone.", ACCENT_LIGHT);
        speak("Last Gemma correction undone.");
    }

    static void updateSmartCheckButton() {
        if (smartCheckBtn != null) {
            smartCheckBtn.setText(smartCheckRunning ? "Gemma Checking..." : "Gemma Check");
            smartCheckBtn.setEnabled(!smartCheckRunning);
        }
    }

    static String jsonEscape(String text) {
        return text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }

    static String readAll(InputStream stream) throws IOException {
        if (stream == null) return "";
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] data = new byte[4096];
        int read;
        while ((read = stream.read(data)) != -1) {
            buffer.write(data, 0, read);
        }
        return buffer.toString("UTF-8");
    }

    static String readJsonStringField(String json, String fieldName) {
        String key = "\"" + fieldName + "\"";
        int keyIndex = json.indexOf(key);
        if (keyIndex < 0) return null;
        int colon = json.indexOf(':', keyIndex + key.length());
        if (colon < 0) return null;
        int start = json.indexOf('"', colon + 1);
        if (start < 0) return null;

        StringBuilder value = new StringBuilder();
        boolean escaping = false;
        for (int i = start + 1; i < json.length(); i++) {
            char ch = json.charAt(i);
            if (escaping) {
                switch (ch) {
                    case 'n': value.append('\n'); break;
                    case 'r': value.append('\r'); break;
                    case 't': value.append('\t'); break;
                    case '"': value.append('"'); break;
                    case '\\': value.append('\\'); break;
                    default: value.append(ch); break;
                }
                escaping = false;
            } else if (ch == '\\') {
                escaping = true;
            } else if (ch == '"') {
                return value.toString();
            } else {
                value.append(ch);
            }
        }
        return null;
    }

    static String shortError(String message) {
        if (message == null || message.trim().isEmpty()) return "Unknown error";
        String clean = message.replaceAll("\\s+", " ").trim();
        return clean.length() <= 110 ? clean : clean.substring(0, 107) + "...";
    }

    // ==========================================================
    //  UI HELPERS
    // ==========================================================
    static void showSuggestion(String msg, Color color) {
        SwingUtilities.invokeLater(() -> {
            suggestionLabel.setText(msg);
            suggestionLabel.setForeground(color);
        });
    }

    static void updateAnalytics() {
        SwingUtilities.invokeLater(() -> {
            long mins = (System.currentTimeMillis() - sessionStart) / 60000;
            int wpm = (mins > 0) ? (int)(totalWords / mins) : totalWords;
            int acc = (totalWords > 0) ? (int)((correctWords * 100.0) / totalWords) : 100;
            wordsLabel.setText(String.valueOf(totalWords));
            wrongLabel.setText(String.valueOf(wrongWords));
            wpmLabel.setText(wpm + " WPM");
            accuracyLabel.setText(acc + "%");
            if (timeLabel != null) {
                timeLabel.setText(getTimerText());
                timeLabel.setForeground(testRunning ? WARN : ACCENT_LIGHT);
            }
            accuracyLabel.setForeground(acc >= 80 ? SUCCESS : acc >= 60 ? WARN : DANGER);
        });
    }

    static String getTimerText() {
        if (!testRunning) return "--";
        long remainingMs = Math.max(0, testEndTime - System.currentTimeMillis());
        long seconds = (remainingMs + 999) / 1000;
        return seconds + "s";
    }

    static String getLastTypedWord() {
        String txt = typingArea.getText().trim();
        if (txt.isEmpty()) return "";

        String[] words = txt.split("\\s+");
        return words.length == 0 ? "" : words[words.length - 1];
    }

    static void readStats() {
        long mins = (System.currentTimeMillis() - sessionStart) / 60000;
        int wpm = (mins > 0) ? (int)(totalWords / mins) : totalWords;
        int acc = (totalWords > 0) ? (int)((correctWords * 100.0) / totalWords) : 100;
        String stats = "Total words " + totalWords
                + ". Wrong words " + wrongWords
                + ". Speed " + wpm + " words per minute"
                + ". Accuracy " + acc + " percent.";
        showSuggestion("  " + stats, ACCENT_LIGHT);
    }

    static void resetPracticeStats() {
        typingArea.setText("");
        currentWord = "";
        pendingSmartOriginal = "";
        pendingSmartCorrection = "";
        lastSmartUndoText = "";
        totalWords = correctWords = wrongWords = 0;
        sessionStart = System.currentTimeMillis();
        currentWordLabel.setText("--");
        updateAnalytics();
    }

    static void startTimedTest() {
        resetPracticeStats();
        weakPracticeMode = false;
        testRunning = true;
        testEndTime = System.currentTimeMillis() + testDurationSeconds * 1000L;
        if (testTimer != null) testTimer.stop();
        testTimer = new javax.swing.Timer(250, e -> {
            updateAnalytics();
            if (System.currentTimeMillis() >= testEndTime) {
                finishTimedTest();
            }
        });
        testTimer.start();
        showSuggestion("  1 minute test started. Type as much as you can.", ACCENT_LIGHT);
        speak("One minute typing test started.");
        typingArea.requestFocusInWindow();
    }

    static void finishTimedTest() {
        if (!testRunning) return;
        testRunning = false;
        if (testTimer != null) testTimer.stop();
        updateAnalytics();
        long mins = Math.max(1, testDurationSeconds / 60);
        int wpm = (int)(totalWords / mins);
        int acc = (totalWords > 0) ? (int)((correctWords * 100.0) / totalWords) : 100;
        String result = "Test complete. WPM " + wpm + ", accuracy " + acc
                + "%, mistakes " + wrongWords + ".";
        showSuggestion("  " + result, SUCCESS);
        speak(result);
    }

    static void startWeakPractice() {
        List<String> words = getTopMistakes(8);
        if (words.isEmpty()) {
            showSuggestion("  Make a few mistakes first, then start Weak Words.", WARN);
            return;
        }
        if (testTimer != null) testTimer.stop();
        testRunning = false;
        resetPracticeStats();
        weakPracticeMode = true;
        weakPracticeWords = words;
        weakPracticeIndex = 0;
        showCurrentWeakWord();
        typingArea.requestFocusInWindow();
    }

    static void showCurrentWeakWord() {
        if (!weakPracticeMode || weakPracticeWords.isEmpty()) return;
        String target = weakPracticeWords.get(weakPracticeIndex);
        showSuggestion("  Weak word " + (weakPracticeIndex + 1) + "/"
                + weakPracticeWords.size() + ": type " + target, WARN);
        speak("Type " + target);
    }

    static void handleWeakPracticeWord(String typedWord) {
        if (!weakPracticeMode || weakPracticeWords.isEmpty()) return;
        String target = weakPracticeWords.get(weakPracticeIndex);
        if (normalizeWord(typedWord).equals(normalizeWord(target))) {
            weakPracticeIndex++;
            if (weakPracticeIndex >= weakPracticeWords.size()) {
                weakPracticeMode = false;
                showSuggestion("  Weak words practice complete.", SUCCESS);
                speak("Weak words practice complete.");
            } else {
                showCurrentWeakWord();
            }
        } else {
            showSuggestion("  Try again. Target word: " + target, WARN);
        }
    }

    static File getDesktopFile(String fileName) {
        File currentDir = new File(System.getProperty("user.dir"));
        if (currentDir.getName().equalsIgnoreCase("VOICE ASSISTENCNE SYSTEM")) {
            File parent = currentDir.getParentFile();
            if (parent != null && parent.exists()) {
                return new File(parent, fileName);
            }
        }
        String userHome = System.getProperty("user.home");
        File desktop = new File(userHome, "OneDrive" + File.separator + "Desktop");
        if (desktop.exists()) {
            return new File(desktop, fileName);
        }
        desktop = new File(userHome, "Desktop");
        if (desktop.exists()) {
            return new File(desktop, fileName);
        }
        return new File(fileName);
    }

    static void saveTypedText() {
        String allText = typingArea.getText();
        if (allText.trim().isEmpty()) {
            showSuggestion("  No text to save.", WARN);
            return;
        }

        File file = getDesktopFile("typed_output.txt");
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), "UTF-8")) {
            writer.write(allText);
            showSuggestion("  Saved to Desktop: typed_output.txt", SUCCESS);
            speak("Typed text saved to desktop.");
        } catch (IOException e) {
            showSuggestion("  Save failed: " + e.getMessage(), DANGER);
            speak("Save failed");
        }
    }

    static void saveCurrentOrLastWord() {
        String word = !currentWord.isEmpty() ? currentWord : getLastTypedWord();
        if (word.isEmpty()) {
            showSuggestion("  No word available to save.", WARN);
            return;
        }

        learnCustomWord(word);
        showSuggestion("  Saved custom word: " + word, SUCCESS);
    }

    static void cycleLanguage() {
        int next = (langDropdown.getSelectedIndex() + 1) % langDropdown.getItemCount();
        langDropdown.setSelectedIndex(next);
        langDropdown.requestFocusInWindow();
    }

    static void deleteLastWord() {
        String text = typingArea.getText();
        if (text.isEmpty()) {
            showSuggestion("  No word to delete.", WARN);
            return;
        }

        int end = text.length();
        while (end > 0 && Character.isWhitespace(text.charAt(end - 1))) end--;
        int start = end;
        while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) start--;

        if (start == end) {
            showSuggestion("  No word to delete.", WARN);
            return;
        }

        String deleted = text.substring(start, end);
        typingArea.setText(text.substring(0, start) + text.substring(end));
        currentWord = "";
        currentWordLabel.setText("--");
        updateLiveSuggestion("");
        showSuggestion("  Deleted word: " + deleted, ACCENT_LIGHT);
    }

    static void setAccessibleInfo(JComponent component, String name, String description) {
        component.getAccessibleContext().setAccessibleName(name);
        component.getAccessibleContext().setAccessibleDescription(description);
    }

    static void startAnalyticsTimer() {
        new java.util.Timer(true).scheduleAtFixedRate(new TimerTask() {
            public void run() { updateAnalytics(); }
        }, 1000, 2000);
    }

    // ==========================================================
    //  BUILD UI
    // ==========================================================
    static void buildUI() {
        mainFrame = new JFrame("Typing Assistant");
        mainFrame.getAccessibleContext().setAccessibleName("Typing Assistant");
        mainFrame.getAccessibleContext().setAccessibleDescription(
                "Typing practice assistant with spelling correction and statistics.");
        mainFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        mainFrame.setSize(1000, 680);
        mainFrame.setMinimumSize(new Dimension(820, 560));
        mainFrame.setLocationRelativeTo(null);
        updateFrameTheme();
        mainFrame.setLayout(new BorderLayout());

        mainFrame.add(buildHeader(), BorderLayout.NORTH);
        JPanel content = new JPanel(new BorderLayout(14, 14));
        updatePanelTheme(content);
        content.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        content.add(buildTypingPanel(), BorderLayout.CENTER);
        content.add(buildSidePanel(), BorderLayout.EAST);
        mainFrame.add(content, BorderLayout.CENTER);
        mainFrame.add(buildFooter(), BorderLayout.SOUTH);
        mainFrame.setVisible(true);
        typingArea.requestFocusInWindow();
    }

    static JPanel buildHeader() {
        JPanel panel = new GradientPanel(new Color(26, 30, 55), BG_DARK);
        panel.setLayout(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));

        JPanel titleArea = new JPanel(new BorderLayout(0, 3));
        titleArea.setOpaque(false);
        JLabel title = new JLabel("  Typing Assistant");
        title.setFont(new Font("Segoe UI", Font.BOLD, 20));
        title.setForeground(TEXT_PRIMARY);

        titleArea.add(title, BorderLayout.NORTH);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        controls.setOpaque(false);

        JLabel langLbl = new JLabel("Language:");
        langLbl.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        langLbl.setForeground(TEXT_MUTED);

        langDropdown = new JComboBox<>(new String[]{"English", "Hindi", "Marathi", "Gujarati"});
        langDropdown.setFont(new Font("Segoe UI", Font.BOLD, 13));
        langDropdown.setBackground(BG_INPUT);
        langDropdown.setForeground(TEXT_PRIMARY);
        langDropdown.setPreferredSize(new Dimension(130, 36));
        langDropdown.setFocusable(false);
        setAccessibleInfo(langDropdown, "Language selector",
                "Choose English, Hindi, Marathi, or Gujarati. Press Control L to cycle language.");
        langDropdown.addActionListener(e -> {
            String lang = (String) langDropdown.getSelectedItem();
            loadDictionary(lang);
            currentWord = "";
            pendingSmartOriginal = "";
            pendingSmartCorrection = "";
            currentWordLabel.setText("--");
            showSuggestion("  Dictionary: " + lang + " (" + dictionary.size() + " words)", ACCENT_LIGHT);
            
            // Clear any queued speech and play beep so the notification is instant & noticeable
            Toolkit.getDefaultToolkit().beep();
            speechQueue.clear();
            
            String voiceMsg = "Language changed to " + lang + ". " + 
                            dictionary.size() + " words loaded. " +
                            "Start typing now.";
            speak(voiceMsg);
        });

        JButton voiceBtn = makeBtn("Voice ON", ACCENT);
        setAccessibleInfo(voiceBtn, "Voice toggle", "Turn typing voice feedback on or off.");
        voiceBtn.addActionListener(e -> {
            voiceOn = !voiceOn;
            voiceBtn.setText(voiceOn ? "Voice ON" : "Voice OFF");
            voiceBtn.setBackground(voiceOn ? ACCENT : new Color(60, 65, 90));
            if (voiceOn) {
                speak("Voice enabled.");
            } else {
                speechQueue.clear();
            }
            typingArea.requestFocusInWindow();
        });

        smartCheckBtn = makeBtn("Gemma Check", new Color(55, 60, 88));
        setAccessibleInfo(smartCheckBtn, "Gemma smart check",
                "Check the full typed text with the local Gemma 3 model. Keyboard shortcut F7.");
        smartCheckBtn.addActionListener(e -> {
            requestSmartCheck();
            typingArea.requestFocusInWindow();
        });

        themeBtn = makeBtn("Dark Mode", ACCENT);
        setAccessibleInfo(themeBtn, "Theme toggle", "Toggle between dark and light theme.");
        themeBtn.addActionListener(e -> {
            toggleTheme();
            typingArea.requestFocusInWindow();
        });

        exportBtn = makeBtn("Export CSV", new Color(55, 60, 88));
        setAccessibleInfo(exportBtn, "Export statistics", "Export session statistics to CSV file.");
        exportBtn.addActionListener(e -> {
            exportToCSV();
            weakWordManager.saveWeakWordsToFile();
            typingArea.requestFocusInWindow();
        });

        weakWordsBtn = makeBtn("Practice Weak Words", new Color(239, 68, 68));
        setAccessibleInfo(weakWordsBtn, "Weak words practice", "Practice words you frequently mistype.");
        weakWordsBtn.addActionListener(e -> {
            speak("Starting weak words practice session.");
            startWeakWordsPractice();
            typingArea.requestFocusInWindow();
        });

        weakWordsSummaryBtn = makeBtn("Weak Words Summary", new Color(251, 191, 36));
        setAccessibleInfo(weakWordsSummaryBtn, "Weak words report", "Show summary of your weak words and mistakes.");
        weakWordsSummaryBtn.addActionListener(e -> {
            speak("Opening weak words summary report.");
            showWeakWordsSummary();
            typingArea.requestFocusInWindow();
        });

        JButton clearBtn = makeBtn("Clear", new Color(55, 60, 88));
        setAccessibleInfo(clearBtn, "Clear typing area", "Clear typed text and reset practice statistics.");
        clearBtn.addActionListener(e -> {
            if (testTimer != null) testTimer.stop();
            testRunning = false;
            weakPracticeMode = false;
            resetPracticeStats();
            showSuggestion("  Screen cleared. Start typing...", TEXT_MUTED);
        });

        controls.add(langLbl);
        controls.add(langDropdown);
        controls.add(voiceBtn);
        controls.add(smartCheckBtn);
        controls.add(themeBtn);
        controls.add(exportBtn);
        controls.add(weakWordsBtn);
        controls.add(weakWordsSummaryBtn);
        controls.add(clearBtn);
        panel.add(titleArea, BorderLayout.WEST);
        panel.add(controls, BorderLayout.EAST);
        return panel;
    }

    static JPanel buildTypingPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(BG_DARK);

        JPanel wordRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        wordRow.setBackground(BG_CARD);
        wordRow.setBorder(new RoundedBorder(CLR_BORDER, 10));
        JLabel cwTitle = new JLabel("  Typing now:");
        setAccessibleInfo(cwTitle, "Typing now label", "Shows the word currently being typed.");
        cwTitle.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        cwTitle.setForeground(TEXT_MUTED);
        currentWordLabel = new JLabel("--");
        setAccessibleInfo(currentWordLabel, "Current word", "Current word being typed.");
        currentWordLabel.setFont(new Font("Courier New", Font.BOLD, 20));
        currentWordLabel.setForeground(ACCENT_LIGHT);
        wordRow.add(cwTitle);
        wordRow.add(currentWordLabel);

        typingArea = new JTextArea();
        // Nirmala UI supports Devanagari (Marathi/Hindi) and Gujarati scripts
        typingArea.setFont(new Font("Nirmala UI", Font.PLAIN, 22));
        typingArea.setBackground(BG_INPUT);
        typingArea.setForeground(TEXT_PRIMARY);
        typingArea.setCaretColor(ACCENT_LIGHT);
        typingArea.setLineWrap(true);
        typingArea.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        // editable=false + custom KeyListener so we control every keystroke
        typingArea.setEditable(false);
        setAccessibleInfo(typingArea, "Typing area",
                "Main typing area. Type text here.");

        JScrollPane scroll = new JScrollPane(typingArea);
        scroll.getViewport().setBackground(BG_INPUT);
        scroll.setBorder(new RoundedBorder(CLR_BORDER, 12));

        JPanel suggBox = new JPanel(new BorderLayout());
        suggBox.setBackground(BG_CARD);
        suggBox.setBorder(new RoundedBorder(CLR_BORDER, 10));
        suggBox.setPreferredSize(new Dimension(0, 52));
        suggestionLabel = new JLabel("  Start typing... letters will be spoken aloud.");
        setAccessibleInfo(suggestionLabel, "Suggestion and status",
                "Spoken and visual spelling suggestions, correction prompts, and status messages.");
        suggestionLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        suggestionLabel.setForeground(TEXT_MUTED);
        suggestionLabel.setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 0));
        suggBox.add(suggestionLabel, BorderLayout.CENTER);

        // KEY LISTENER
        // NOTE: For Indic script input (Marathi, Gujarati), characters arrive via keyTyped
        // (after IME composition), NOT keyPressed. So all word-character input must be
        // handled in keyTyped to support both Latin and Indic scripts.
        typingArea.addKeyListener(new KeyAdapter() {
            public void keyPressed(KeyEvent e) {
                int code = e.getKeyCode();
                boolean ctrl = e.isControlDown();
                boolean alt = e.isAltDown();

                // Intercept suggestions if active
                if (!currentWord.isEmpty() && activeSuggestions != null && !activeSuggestions.isEmpty()) {
                    if (code == KeyEvent.VK_1 || code == KeyEvent.VK_NUMPAD1) {
                        applySuggestion(0);
                        e.consume();
                        return;
                    } else if (code == KeyEvent.VK_2 || code == KeyEvent.VK_NUMPAD2) {
                        applySuggestion(1);
                        e.consume();
                        return;
                    } else if (code == KeyEvent.VK_3 || code == KeyEvent.VK_NUMPAD3) {
                        applySuggestion(2);
                        e.consume();
                        return;
                    } else if (code == KeyEvent.VK_4 || code == KeyEvent.VK_NUMPAD4) {
                        applySuggestion(3);
                        e.consume();
                        return;
                    } else if (code == KeyEvent.VK_5 || code == KeyEvent.VK_NUMPAD5) {
                        applySuggestion(4);
                        e.consume();
                        return;
                    } else if (code == KeyEvent.VK_0 || code == KeyEvent.VK_NUMPAD0) {
                        skipSuggestion();
                        e.consume();
                        return;
                    }
                    
                    if (code == KeyEvent.VK_DOWN) {
                        selectedSuggestionIndex = (selectedSuggestionIndex + 1) % activeSuggestions.size();
                        renderSuggestions();
                        if (selectedSuggestionIndex >= 0 && selectedSuggestionIndex < activeSuggestions.size()) {
                            speak((selectedSuggestionIndex + 1) + ": " + activeSuggestions.get(selectedSuggestionIndex).word);
                        }
                        e.consume();
                        return;
                    } else if (code == KeyEvent.VK_UP) {
                        if (selectedSuggestionIndex <= 0) {
                            selectedSuggestionIndex = activeSuggestions.size() - 1;
                        } else {
                            selectedSuggestionIndex--;
                        }
                        renderSuggestions();
                        if (selectedSuggestionIndex >= 0 && selectedSuggestionIndex < activeSuggestions.size()) {
                            speak((selectedSuggestionIndex + 1) + ": " + activeSuggestions.get(selectedSuggestionIndex).word);
                        }
                        e.consume();
                        return;
                    }
                    
                    if (code == KeyEvent.VK_ENTER || code == KeyEvent.VK_TAB) {
                        int index = (selectedSuggestionIndex >= 0) ? selectedSuggestionIndex : (code == KeyEvent.VK_TAB ? 0 : -1);
                        if (index >= 0 && index < activeSuggestions.size()) {
                            applySuggestion(index);
                            e.consume();
                            return;
                        }
                    }
                }

                if (alt && code == KeyEvent.VK_ENTER) {
                    applySmartSuggestion();
                    e.consume();
                } else if (alt && code == KeyEvent.VK_Z) {
                    undoSmartCorrection();
                    e.consume();
                } else if (code == KeyEvent.VK_ESCAPE) {
                    dismissSmartSuggestion();
                    e.consume();
                } else if (ctrl && code == KeyEvent.VK_S) {
                    saveTypedText();
                    e.consume();
                } else if (ctrl && code == KeyEvent.VK_L) {
                    cycleLanguage();
                    e.consume();
                } else if (ctrl && code == KeyEvent.VK_BACK_SPACE) {
                    deleteLastWord();
                    e.consume();
                } else if (code == KeyEvent.VK_SPACE) {
                    // SPACE: spell check word
                    if (!currentWord.isEmpty()) {
                        String completedWord = currentWord;
                        checkWord(currentWord);
                        handleWeakPracticeWord(completedWord);
                        typingArea.append(" ");
                        currentWord = "";
                        currentWordLabel.setText("--");
                    }
                    speak("space");
                    e.consume();
                } else if (code == KeyEvent.VK_ENTER) {
                    if (!currentWord.isEmpty()) {
                        String completedWord = currentWord;
                        checkWord(currentWord);
                        handleWeakPracticeWord(completedWord);
                    }
                    typingArea.append("\n");
                    currentWord = "";
                    currentWordLabel.setText("--");
                    e.consume();
                } else if (code == KeyEvent.VK_BACK_SPACE) {
                    String text = typingArea.getText();
                    if (!text.isEmpty()) {
                        // Handle multi-byte Unicode (Devanagari chars may be 1 char but
                        // combining marks mean we remove the last codepoint safely)
                        int newLen = text.length() - 1;
                        // If previous char is a combining mark, remove it too
                        while (newLen > 0) {
                            int type = Character.getType(text.charAt(newLen - 1));
                            if (type == Character.NON_SPACING_MARK ||
                                type == Character.COMBINING_SPACING_MARK) {
                                newLen--;
                            } else {
                                break;
                            }
                        }
                        typingArea.setText(text.substring(0, newLen));
                        if (!currentWord.isEmpty()) {
                            // Rebuild currentWord to stay in sync
                            currentWord = currentWord.isEmpty() ? "" :
                                currentWord.substring(0, Math.max(0, currentWord.length() - 1));
                            currentWordLabel.setText(currentWord.isEmpty() ? "--" : currentWord);
                            updateLiveSuggestion(currentWord);
                        } else {
                            updateLiveSuggestion("");
                        }
                    }
                    e.consume();
                } else if (code == KeyEvent.VK_F1) {
                    speak("Help menu. Available shortcuts: "
                        + "F1: Help guide. "
                        + "F2: Read entire text. "
                        + "F3: Read current word and suggestions. "
                        + "F4: Read typing stats. "
                        + "F6: Save current word. "
                        + "F7: Gemma spelling check. "
                        + "F8: Read mistake history. "
                        + "F9: Practice weak words. "
                        + "F10: One minute typing test. "
                        + "Control L: Change language. "
                        + "Control Backspace: Delete last word. "
                        + "Use number keys 1 to 5 to autocomplete suggestions, or 0 to skip.");
                    showSuggestion("  Accessibility Help Guide spoken.", ACCENT_LIGHT);
                    e.consume();
                } else if (code == KeyEvent.VK_F2) {
                    String text = typingArea.getText().trim();
                    if (text.isEmpty()) {
                        speak("Typing area is empty.");
                        showSuggestion("  Typing area is empty.", WARN);
                    } else {
                        speak("Reading text: " + text);
                        showSuggestion("  Reading entire text...", ACCENT_LIGHT);
                    }
                    e.consume();
                } else if (code == KeyEvent.VK_F3) {
                    if (!currentWord.isEmpty()) {
                        speak("Current word: " + currentWord);
                        if (!activeSuggestions.isEmpty()) {
                            StringBuilder voiceAnnounce = new StringBuilder(". Suggestions: ");
                            for (int i = 0; i < activeSuggestions.size(); i++) {
                                voiceAnnounce.append("Press ").append(i+1).append(" for ").append(activeSuggestions.get(i).word).append(". ");
                            }
                            speak(voiceAnnounce.toString());
                        }
                    } else {
                        showSuggestion("  No word being typed.", WARN);
                        speak("No word being typed.");
                    }
                    e.consume();
                } else if (code == KeyEvent.VK_F4) {
                    readStats();
                    e.consume();
                } else if (code == KeyEvent.VK_F6) {
                    saveCurrentOrLastWord();
                    e.consume();
                } else if (code == KeyEvent.VK_F7) {
                    requestSmartCheck();
                    e.consume();
                } else if (code == KeyEvent.VK_F8) {
                    showMistakeHistory();
                    e.consume();
                } else if (code == KeyEvent.VK_F9) {
                    startWeakPractice();
                    e.consume();
                } else if (code == KeyEvent.VK_F10) {
                    startTimedTest();
                    e.consume();
                }
                // NOTE: Do NOT handle word characters here for keyPressed.
                // Latin chars handled in keyTyped below. This prevents double-input.
            }

            @Override
            public void keyTyped(KeyEvent e) {
                char c = e.getKeyChar();
                // Skip control chars, tabs, newlines etc (already handled in keyPressed)
                if (c == KeyEvent.CHAR_UNDEFINED) { e.consume(); return; }
                if (c < 32 && c != KeyEvent.VK_BACK_SPACE) { e.consume(); return; }
                if (c == ' ') { e.consume(); return; }  // handled in keyPressed
                if (c == '\n' || c == '\r') { e.consume(); return; }
                if (c == '\t') { e.consume(); return; }

                if (isWordCharacter(c)) {
                    appendTypedCharacter(c);
                    e.consume();
                }
            }
        });

        panel.add(wordRow, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        panel.add(suggBox, BorderLayout.SOUTH);
        return panel;
    }

    static JPanel buildSidePanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(BG_DARK);
        panel.setPreferredSize(new Dimension(230, 0));
        panel.add(makeStatCard("Total Words", "0", TEXT_PRIMARY, "words"));
        panel.add(Box.createVerticalStrut(10));
        panel.add(makeStatCard("Wrong Words", "0", DANGER, "wrong"));
        panel.add(Box.createVerticalStrut(10));
        panel.add(makeStatCard("Speed", "0 WPM", ACCENT, "wpm"));
        panel.add(Box.createVerticalStrut(10));
        panel.add(makeStatCard("Accuracy", "100%", SUCCESS, "acc"));
        panel.add(Box.createVerticalStrut(10));
        panel.add(makeStatCard("Time", "--", ACCENT_LIGHT, "time"));
        panel.add(Box.createVerticalStrut(10));
        panel.add(makePracticeCard());
        panel.add(Box.createVerticalStrut(10));
        panel.add(makeHowToCard());
        panel.add(Box.createVerticalGlue());
        return panel;
    }

    static JPanel makeStatCard(String title, String val, Color vc, String tag) {
        JPanel c = new JPanel(new BorderLayout(4, 4));
        c.setBackground(BG_CARD);
        c.setBorder(BorderFactory.createCompoundBorder(
            new RoundedBorder(CLR_BORDER, 12), BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
        JLabel tl = new JLabel(title);
        setAccessibleInfo(tl, title + " label", "Statistic label for " + title + ".");
        tl.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        tl.setForeground(TEXT_MUTED);
        JLabel vl = new JLabel(val);
        setAccessibleInfo(vl, title + " value", "Current value for " + title + ".");
        vl.setFont(new Font("Segoe UI", Font.BOLD, 22));
        vl.setForeground(vc);
        c.add(tl, BorderLayout.NORTH);
        c.add(vl, BorderLayout.CENTER);
        switch (tag) {
            case "words": wordsLabel = vl; break;
            case "wrong": wrongLabel = vl; break;
            case "wpm": wpmLabel = vl; break;
            case "acc": accuracyLabel = vl; break;
            case "time": timeLabel = vl; break;
        }
        return c;
    }

    static JPanel makePracticeCard() {
        JPanel c = new JPanel(new GridLayout(2, 1, 0, 8));
        c.setBackground(BG_CARD);
        c.setBorder(BorderFactory.createCompoundBorder(
            new RoundedBorder(CLR_BORDER, 12), BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 105));

        JButton testBtn = makeBtn("1 Min Test", ACCENT);
        setAccessibleInfo(testBtn, "One minute typing test",
                "Start a one minute typing test. Keyboard shortcut F10.");
        testBtn.addActionListener(e -> startTimedTest());

        JButton weakBtn = makeBtn("Weak Words", new Color(55, 60, 88));
        setAccessibleInfo(weakBtn, "Weak words practice",
                "Practice the most common mistakes from this session. Keyboard shortcut F9.");
        weakBtn.addActionListener(e -> startWeakPractice());

        c.add(testBtn);
        c.add(weakBtn);
        return c;
    }

    static JPanel makeHowToCard() {
        JPanel c = new JPanel(new BorderLayout(4, 8));
        c.setBackground(BG_CARD);
        c.setBorder(BorderFactory.createCompoundBorder(
            new RoundedBorder(CLR_BORDER, 12), BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 275));
        JLabel t = new JLabel("How To Use");
        setAccessibleInfo(t, "How to use", "Keyboard shortcut list.");
        t.setFont(new Font("Segoe UI", Font.BOLD, 13));
        t.setForeground(TEXT_PRIMARY);
        String[] tips = {"  Type letter -> spoken aloud", "  SPACE -> speak word + check",
            "  Mistakes -> corrected automatically", "  F1 -> help guide",
            "  F2 -> read entire text", "  F6 -> save custom word", 
            "  F7 -> Gemma smart check", "  Alt+Enter -> apply Gemma suggestion", 
            "  Esc -> keep original text", "  Alt+Z -> undo Gemma correction", 
            "  F8 -> mistake history", "  F9 -> weak words", 
            "  F10 -> 1 min test", "  F3 -> show current word", 
            "  F4 -> show stats", "  Ctrl+S -> save text", 
            "  Ctrl+L -> language", "  Ctrl+Backspace -> delete word"};
        JPanel tp = new JPanel(new GridLayout(tips.length, 1, 0, 4));
        tp.setOpaque(false);
        for (String tip : tips) {
            JLabel l = new JLabel(tip);
            setAccessibleInfo(l, tip.trim(), "Shortcut: " + tip.trim());
            l.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            l.setForeground(TEXT_MUTED);
            tp.add(l);
        }
        c.add(t, BorderLayout.NORTH);
        c.add(tp, BorderLayout.CENTER);
        return c;
    }

    static JPanel buildFooter() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BG_CARD);
        p.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, CLR_BORDER));
        p.setPreferredSize(new Dimension(0, 34));
        JLabel l = new JLabel("  Typing Practice");
        l.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        l.setForeground(TEXT_MUTED);
        JLabel r = new JLabel("  ");
        r.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        r.setForeground(TEXT_MUTED);
        p.add(l, BorderLayout.WEST);
        p.add(r, BorderLayout.EAST);
        return p;
    }

    static JButton makeBtn(String text, Color bg) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("Segoe UI", Font.BOLD, 13));
        btn.setBackground(bg);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setBorderPainted(false);
        btn.setOpaque(true);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createEmptyBorder(8, 18, 8, 18));
        final Color orig = bg;
        btn.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { btn.setBackground(orig.brighter()); }
            public void mouseExited(MouseEvent e) { btn.setBackground(orig); }
        });
        return btn;
    }

    // ── THEME SYSTEM (Phase A) ─────────────────────────────
    static void toggleTheme() {
        isDarkTheme = !isDarkTheme;
        applyThemeToAllComponents();
        mainFrame.repaint();
        mainFrame.revalidate();
        themeBtn.setText(isDarkTheme ? "Dark Mode" : "Light Mode");
        showSuggestion("  Theme changed to " + (isDarkTheme ? "Dark" : "Light") + " mode.", ACCENT_LIGHT);
        speak("Theme changed.");
    }

    static void applyThemeToAllComponents() {
        Color bg = isDarkTheme ? BG_DARK : BG_LIGHT;
        Color card = isDarkTheme ? BG_CARD : BG_CARD_LIGHT;
        Color input = isDarkTheme ? BG_INPUT : BG_INPUT_LIGHT;
        Color textPrimary = isDarkTheme ? TEXT_PRIMARY : TEXT_PRIMARY_LIGHT;
        Color textMuted = isDarkTheme ? TEXT_MUTED : TEXT_MUTED_LIGHT;

        // Main frame & content pane
        mainFrame.getContentPane().setBackground(bg);
        
        // Typing area
        typingArea.setBackground(input);
        typingArea.setForeground(textPrimary);
        
        // Labels
        suggestionLabel.setForeground(textMuted);
        wpmLabel.setForeground(textPrimary);
        accuracyLabel.setForeground(textPrimary);
        wordsLabel.setForeground(textPrimary);
        wrongLabel.setForeground(textPrimary);
        currentWordLabel.setForeground(ACCENT_LIGHT);
        timeLabel.setForeground(textPrimary);
        
        // Dropdowns & Components
        langDropdown.setBackground(input);
        langDropdown.setForeground(textPrimary);
    }

    static void updateFrameTheme() {
        Color bgColor = isDarkTheme ? BG_DARK : BG_LIGHT;
        mainFrame.getContentPane().setBackground(bgColor);
    }

    static void updatePanelTheme(JPanel panel) {
        Color bgColor = isDarkTheme ? BG_DARK : BG_LIGHT;
        panel.setBackground(bgColor);
    }

    static Color getBgColor() { return isDarkTheme ? BG_DARK : BG_LIGHT; }
    static Color getCardColor() { return isDarkTheme ? BG_CARD : BG_CARD_LIGHT; }
    static Color getInputColor() { return isDarkTheme ? BG_INPUT : BG_INPUT_LIGHT; }
    static Color getPrimaryText() { return isDarkTheme ? TEXT_PRIMARY : TEXT_PRIMARY_LIGHT; }
    static Color getMutedText() { return isDarkTheme ? TEXT_MUTED : TEXT_MUTED_LIGHT; }
    static Color getBorderColor() { return isDarkTheme ? CLR_BORDER : CLR_BORDER_LIGHT; }

    // ── CSV EXPORT (Phase A) ───────────────────────────────
    static void exportToCSV() {
        try {
            String fileName = "typing_stats_" + System.currentTimeMillis() + ".csv";
            File file = getDesktopFile(fileName);
            try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), "UTF-8")) {
                writer.write("Typing Session Statistics\n");
                writer.write("Generated," + new java.util.Date() + "\n\n");

                writer.write("Metric,Value\n");
                writer.write("Total Words," + totalWords + "\n");
                writer.write("Correct Words," + correctWords + "\n");
                writer.write("Wrong Words," + wrongWords + "\n");
                long accuracy = totalWords > 0 ? (correctWords * 100) / totalWords : 0;
                writer.write("Accuracy (%)," + accuracy + "\n");

                long elapsedSeconds = (System.currentTimeMillis() - sessionStart) / 1000;
                double wpm = elapsedSeconds > 0 ? (totalWords / (elapsedSeconds / 60.0)) : 0;
                writer.write("Words Per Minute (WPM)," + String.format("%.2f", wpm) + "\n");
                writer.write("Session Duration (sec)," + elapsedSeconds + "\n");
                writer.write("Language," + currentLanguage + "\n\n");

                writer.write("Common Mistakes\n");
                writer.write("Word,Count\n");
                List<String> topMistakes = getTopMistakes(10);
                for (String mistake : topMistakes) {
                    int count = mistakeHistory.getOrDefault(mistake, 0);
                    writer.write(mistake + "," + count + "\n");
                }
            }
            showSuggestion("  Stats exported to Desktop: " + fileName, SUCCESS);
            speak("Statistics exported to Desktop.");
        } catch (IOException e) {
            showSuggestion("  Export failed: " + e.getMessage(), DANGER);
            speak("Export failed.");
        }
    }

    // ── WEAK WORDS FEATURE (Accessibility for Blind Users) ─────
    static void startWeakWordsPractice() {
        Map<String, Integer> weak = weakWordManager.getWeakWordsWithCounts();
        
        if (weak.isEmpty()) {
            showSuggestion("  No weak words yet. Keep practicing!", SUCCESS);
            speak("No weak words to practice yet.");
            return;
        }
        
        weakPracticeMode = true;
        weakPracticeWords = new ArrayList<>(weak.keySet());
        weakPracticeIndex = 0;
        
        if (testTimer != null) testTimer.stop();
        resetPracticeStats();
        
        typingArea.setText("");
        showSuggestion("  Weak Words Practice Mode - Type carefully!", WARN);
        speak("Weak words practice mode started. " + weak.size() + " words to practice.");
        
        String guidance = "Practice these weak words: ";
        guidance += String.join(", ", weakPracticeWords);
        speak(guidance);
        
        updateAnalytics();
    }

    static void showWeakWordsSummary() {
        String summary = weakWordManager.getDetailedReport();
        String voiceSummary = weakWordManager.getVoiceSummary();
        
        showSuggestion("  " + voiceSummary, ACCENT_LIGHT);
        speak(voiceSummary);
        
        // Show dialog for visual users
        JTextArea textArea = new JTextArea(summary);
        textArea.setEditable(false);
        textArea.setFont(new Font("Nirmala UI", Font.PLAIN, 12));
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);
        textArea.setForeground(TEXT_PRIMARY);
        textArea.setBackground(BG_CARD);
        
        JScrollPane scrollPane = new JScrollPane(textArea);
        scrollPane.setPreferredSize(new Dimension(400, 300));
        
        JOptionPane.showMessageDialog(
            mainFrame,
            scrollPane,
            "Weak Words Summary",
            JOptionPane.INFORMATION_MESSAGE
        );
    }

}

class GradientPanel extends JPanel {
    private final Color top, bottom;
    GradientPanel(Color t, Color b) { top = t; bottom = b; setOpaque(false); }
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setPaint(new GradientPaint(0, 0, top, 0, getHeight(), bottom));
        g2.fillRect(0, 0, getWidth(), getHeight());
        super.paintComponent(g);
    }
}

class RoundedBorder implements Border {
    private final Color color;
    private final int radius;
    RoundedBorder(Color c, int r) { color = c; radius = r; }
    public Insets getBorderInsets(Component c) { return new Insets(radius, radius, radius, radius); }
    public boolean isBorderOpaque() { return false; }
    public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(c.getBackground());
        g2.fill(new RoundRectangle2D.Double(x+1, y+1, w-2, h-2, radius*2, radius*2));
        g2.setColor(color);
        g2.draw(new RoundRectangle2D.Double(x, y, w-1, h-1, radius*2, radius*2));
    }
}
