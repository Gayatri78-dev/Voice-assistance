# Gemma Smart Correction

The app uses the local `gemma3:1b` model through Ollama.

## One-time setup

Run:

```bat
setup_gemma.bat
```

The script installs Ollama when needed and downloads the Gemma 3 1B model.
The model runs locally after download.

## Use

1. Start the app with `run.bat`.
2. Type a sentence.
3. Press `F7` to run Gemma smart correction.
4. Press `Alt+Enter` to apply the displayed suggestion.
5. Press `Esc` to keep the original text.
6. Press `Alt+Z` to undo the last Gemma correction.

