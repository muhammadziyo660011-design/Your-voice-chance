(function () {
  if (!window.AndroidSpeech || window.SpeechRecognition || window.webkitSpeechRecognition) return;

  function Recognition() {
    this.lang = "";
    this.continuous = false;
    this.interimResults = false;
    this.maxAlternatives = 1;
    this.onstart = null;
    this.onresult = null;
    this.onerror = null;
    this.onend = null;
  }

  Recognition.prototype.start = function () {
    if (this.started) throw new Error("Recognition has already started");
    this.started = true;
    window.androidSpeechRecognition = this;
    window.AndroidSpeech.start(this.lang || navigator.language || "en-US");
  };
  Recognition.prototype.stop = function () {
    window.AndroidSpeech.stop();
  };
  Recognition.prototype.abort = function () {
    window.AndroidSpeech.cancel();
  };

  window.SpeechRecognition = Recognition;
  window.__androidSpeechStart = function () {
    var recognition = window.androidSpeechRecognition;
    if (recognition && recognition.onstart) recognition.onstart();
  };
  window.__androidSpeechResult = function (transcript, isFinal) {
    var recognition = window.androidSpeechRecognition;
    if (!recognition || !recognition.onresult) return;
    var result = [{ transcript: transcript }];
    result.isFinal = isFinal;
    recognition.onresult({ resultIndex: 0, results: [result] });
  };
  window.__androidSpeechError = function (error) {
    var recognition = window.androidSpeechRecognition;
    if (recognition && recognition.onerror) recognition.onerror({ error: error });
  };
  window.__androidSpeechEnd = function () {
    var recognition = window.androidSpeechRecognition;
    if (!recognition) return;
    recognition.started = false;
    if (recognition.onend) recognition.onend();
  };
})();
