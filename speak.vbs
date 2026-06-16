Set sapi = CreateObject("SAPI.SpVoice")
sapi.Rate = 0
sapi.Volume = 100

Dim text, lang
text = WScript.Arguments(0)
lang = ""
If WScript.Arguments.Count > 1 Then
    lang = LCase(WScript.Arguments(1))
End If

On Error Resume Next
Dim selectedVoice
Set selectedVoice = Nothing

If lang = "hindi" Then
    Set voices = sapi.GetVoices("Language=439") ' Hindi LCID
    If voices.Count > 0 Then Set selectedVoice = voices.Item(0)
ElseIf lang = "marathi" Then
    Set voices = sapi.GetVoices("Language=44e") ' Marathi LCID
    If voices.Count > 0 Then 
        Set selectedVoice = voices.Item(0)
    Else
        ' Fallback to Hindi voice for Devanagari script if Marathi voice is not installed
        Set voices = sapi.GetVoices("Language=439")
        If voices.Count > 0 Then Set selectedVoice = voices.Item(0)
    End If
ElseIf lang = "gujarati" Then
    Set voices = sapi.GetVoices("Language=447") ' Gujarati LCID
    If voices.Count > 0 Then Set selectedVoice = voices.Item(0)
End If

' Fallback/default to English voice if no language-specific voice is found or selected
If selectedVoice Is Nothing Then
    Set voices = sapi.GetVoices("Language=409") ' English (US) LCID
    If voices.Count > 0 Then
        Set selectedVoice = voices.Item(0)
    Else
        Set voices = sapi.GetVoices("Language=809") ' English (UK) LCID
        If voices.Count > 0 Then Set selectedVoice = voices.Item(0)
    End If
End If

' Apply selected voice
If Not selectedVoice Is Nothing Then
    Set sapi.Voice = selectedVoice
End If
On Error GoTo 0

sapi.Speak text
