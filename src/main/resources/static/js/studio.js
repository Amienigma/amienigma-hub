// Studio toy glue: UI ⇄ C++/WASM engine (step808) ⇄ Web Audio. No work happens while stopped.
(function () {
  "use strict";
  var LANES = ["808", "Snare", "Clap", "Hat", "Open"];
  var NOTES = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
  var $ = function (id) { return document.getElementById(id); };
  var M = null, ctx = null, gain = null, analyser = null, source = null, playing = false;
  var loopStart = 0, loopDur = 0, raf = 0, rerenderQueued = false, freq = null;
  var canvas = $("viz"), g2d = canvas.getContext("2d"), status = $("engine-status"), playBtn = $("play");

  function params() {
    return { bpm: +$("bpm").value, swing: +$("swing").value / 100, drive: +$("drive").value / 100 };
  }

  function buildGrid() {
    var grid = $("steps");
    grid.textContent = "";
    for (var l = 0; l < LANES.length; l++) {
      var lab = document.createElement("span");
      lab.className = "lane"; lab.textContent = LANES[l];
      grid.appendChild(lab);
      for (var s = 0; s < 16; s++) {
        var b = document.createElement("button");
        b.type = "button"; b.className = "step";
        b.dataset.lane = l; b.dataset.step = s;
        grid.appendChild(b);
      }
    }
    grid.addEventListener("click", function (e) {
      var b = e.target.closest(".step");
      if (!b) return;
      var l = +b.dataset.lane, s = +b.dataset.step;
      M._st_set(l, s, (M._st_get(l, s) + 1) % 3);
      syncGrid(); changed();
    });
  }

  function syncGrid() {
    var btns = document.querySelectorAll(".step");
    for (var i = 0; i < btns.length; i++) {
      var b = btns[i], v = M._st_get(+b.dataset.lane, +b.dataset.step);
      b.dataset.v = v;
      b.textContent = v === 2 ? "×2" : "";
      b.setAttribute("aria-pressed", v ? "true" : "false");
      b.setAttribute("aria-label", LANES[+b.dataset.lane] + " step " + (+b.dataset.step + 1) + (v === 2 ? ", roll" : v ? ", on" : ", off"));
    }
  }

  function renderBuffer() {
    var p = params();
    var ptr = M._st_render(p.bpm, ctx.sampleRate, p.swing, p.drive);
    var len = M._st_length();
    var buf = ctx.createBuffer(1, len, ctx.sampleRate);
    buf.copyToChannel(M.HEAPF32.subarray(ptr >> 2, (ptr >> 2) + len), 0);
    return buf;
  }

  // Edits while playing swap in at the next bar line so the groove never stumbles.
  function changed() {
    if (!playing || rerenderQueued) return;
    rerenderQueued = true;
    setTimeout(function () {
      rerenderQueued = false;
      if (!playing) return;
      var buf = renderBuffer();
      var now = ctx.currentTime;
      var next = loopStart + Math.ceil((now - loopStart) / loopDur + 1e-6) * loopDur;
      if (next - now < 0.03) next += loopDur;
      var old = source;
      source = ctx.createBufferSource();
      source.buffer = buf; source.loop = true; source.connect(gain);
      source.start(next);
      old.stop(next);
      loopStart = next; loopDur = buf.duration;
    }, 60);
  }

  function start() {
    if (!ctx) {
      ctx = new (window.AudioContext || window.webkitAudioContext)();
      gain = ctx.createGain();
      analyser = ctx.createAnalyser();
      analyser.fftSize = 1024; analyser.smoothingTimeConstant = 0.78;
      gain.connect(analyser); analyser.connect(ctx.destination);
      freq = new Uint8Array(analyser.frequencyBinCount);
    }
    ctx.resume();
    gain.gain.value = +$("vol").value / 100;
    var buf = renderBuffer();
    source = ctx.createBufferSource();
    source.buffer = buf; source.loop = true; source.connect(gain);
    loopStart = ctx.currentTime + 0.05; loopDur = buf.duration;
    source.start(loopStart);
    playing = true;
    playBtn.textContent = "■ Stop"; playBtn.setAttribute("aria-pressed", "true");
    status.textContent = "Playing · engine: C++/WASM";
    raf = requestAnimationFrame(frame);
  }

  function stop() {
    playing = false;
    if (source) { try { source.stop(); } catch (e) {} source = null; }
    cancelAnimationFrame(raf);
    if (ctx) ctx.suspend();
    playBtn.textContent = "▶ Play"; playBtn.setAttribute("aria-pressed", "false");
    status.textContent = "Stopped";
    draw(-1, false);
    markStep(-1);
  }

  var lastStep = -2;
  function markStep(s) {
    if (s === lastStep) return;
    var prev = document.querySelectorAll(".step.now");
    for (var i = 0; i < prev.length; i++) prev[i].classList.remove("now");
    if (s >= 0) {
      var cur = document.querySelectorAll('.step[data-step="' + s + '"]');
      for (var j = 0; j < cur.length; j++) cur[j].classList.add("now");
    }
    lastStep = s;
  }

  function draw(step, live) {
    var w = canvas.width, h = canvas.height, n = 0;
    if (live) {
      analyser.getByteFrequencyData(freq);
      n = Math.min(freq.length, 1024);
      M.HEAPU8.set(freq.subarray(0, n), M._st_freq_buffer());
    }
    var ptr = M._st_viz(w, h, n, step, live ? 1 : 0);
    var img = new ImageData(new Uint8ClampedArray(M.HEAPU8.buffer, ptr, w * h * 4).slice(), w, h);
    g2d.putImageData(img, 0, 0);
  }

  function frame() {
    if (!playing) return;
    var t = ctx.currentTime - loopStart;
    var step = t < 0 ? -1 : Math.floor(((t % loopDur) / loopDur) * 16);
    draw(step, true);
    markStep(step);
    raf = requestAnimationFrame(frame);
  }

  function bindRange(id, out, fmt, onChange) {
    var el = $(id);
    el.addEventListener("input", function () {
      $(out).textContent = fmt(+el.value);
      onChange(+el.value);
    });
  }

  function init(mod) {
    M = mod;
    window.__studioReady = true;
    M._st_preset(0);
    buildGrid(); syncGrid();
    draw(-1, false);
    playBtn.disabled = false;
    status.textContent = "Engine ready (C++ → WebAssembly). Press Play.";
    playBtn.addEventListener("click", function () { playing ? stop() : start(); });
    $("preset").addEventListener("change", function () { M._st_preset(+this.value); syncGrid(); changed(); if (!playing) draw(-1, false); });
    bindRange("bpm", "bpm-out", String, changed);
    bindRange("swing", "swing-out", String, changed);
    bindRange("drive", "drive-out", String, changed);
    bindRange("note", "note-out", function (v) { return NOTES[(7 + v + 12) % 12]; }, function (v) { M._st_set_bass_note(v); changed(); });
    bindRange("vol", "vol-out", String, function (v) { if (gain) gain.gain.setTargetAtTime(v / 100, ctx.currentTime, 0.02); });
    document.addEventListener("visibilitychange", function () { if (document.hidden && playing) stop(); });
  }

  if (typeof createStep808 !== "function") { status.textContent = "Engine failed to load."; return; }
  createStep808({ locateFile: function (p) { return "/wasm/" + p; } }).then(init, function (e) {
    status.textContent = "Engine failed to load: " + (e && e.message ? e.message : e);
  });
})();
