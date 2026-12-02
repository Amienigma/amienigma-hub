// step808 — the Amienigma Hub studio toy engine.
// C++17 compiled to WebAssembly with Emscripten. It owns the pattern, synthesises one bar of
// 808 / snare / clap / hats into a float buffer (looped by Web Audio), and paints the neon
// visualiser into an RGBA framebuffer that the page blits to a <canvas>.
//
// No allocation after start-up, no threads, no JS callbacks: the page calls in, reads memory, done.

#include <emscripten/emscripten.h>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <algorithm>

namespace {

constexpr int kLanes = 5;          // 0 808, 1 snare, 2 clap, 3 closed hat, 4 open hat
constexpr int kSteps = 16;
constexpr int kMaxRate = 48000;
constexpr int kMaxBarSamples = kMaxRate * 4;   // a bar at >= 60 BPM fits in 4 s
constexpr int kMaxViz = 960 * 420;
constexpr float kPi = 3.14159265358979f;
constexpr float kCeiling = 0.87f;  // about -1.2 dBFS, same safety ceiling as NOCTURNE

uint8_t pattern[kLanes][kSteps];
float bar[kMaxBarSamples];
int barLength = 0;
int bassNote = 0;                   // semitones from G1
uint8_t freqIn[1024];
uint8_t viz[kMaxViz * 4];

uint32_t rng = 0x9E3779B9u;
inline float noise() {               // xorshift32 in [-1, 1)
    rng ^= rng << 13; rng ^= rng >> 17; rng ^= rng << 5;
    return (rng >> 8) * (1.0f / 8388608.0f) - 1.0f;
}

inline void add(int i, float v) { bar[i % barLength] += v; }   // wraps tails so the loop is seamless

void kick808(int start, int rate, float drive) {
    const float base = 49.0f * std::pow(2.0f, bassNote / 12.0f);
    const int len = std::min(barLength, (int)(rate * 1.1f));
    float phase = 0.f;
    for (int n = 0; n < len; ++n) {
        float t = (float)n / rate;
        float f = base * (1.0f + 2.2f * std::exp(-t * 38.0f));        // pitch drop
        phase += 2.0f * kPi * f / rate;
        float amp = std::exp(-t * 2.6f) * std::min(1.0f, t * 900.0f);  // 1 ms attack, long tail
        float s = std::sin(phase) * amp;
        add(start + n, std::tanh(s * (1.0f + drive * 3.0f)) * 0.82f);
    }
}

void snare(int start, int rate, float gain) {
    const int len = (int)(rate * 0.25f);
    float lp = 0.f, phase = 0.f;
    for (int n = 0; n < len; ++n) {
        float t = (float)n / rate;
        float x = noise();
        lp += 0.35f * (x - lp);
        float hp = x - lp;                                            // crude high-pass for the rattle
        phase += 2.0f * kPi * 185.0f / rate;
        float body = std::sin(phase) * std::exp(-t * 30.0f) * 0.5f;
        add(start + n, (hp * std::exp(-t * 17.0f) * 0.55f + body) * gain);
    }
}

void clap(int start, int rate) {
    const int len = (int)(rate * 0.3f);
    float lp = 0.f;
    for (int n = 0; n < len; ++n) {
        float t = (float)n / rate;
        float burst = 0.f;
        for (int k = 0; k < 3; ++k) {                                  // three quick slaps then the tail
            float tk = t - k * 0.011f;
            if (tk >= 0 && tk < 0.011f) burst = std::max(burst, std::exp(-tk * 260.0f));
        }
        float env = std::max(burst, t > 0.022f ? std::exp(-(t - 0.022f) * 14.0f) * 0.7f : 0.f);
        float x = noise();
        lp += 0.5f * (x - lp);
        add(start + n, (x - lp) * env * 0.5f);
    }
}

void hat(int start, int rate, float decay, float gain) {
    const int len = (int)(rate * std::min(0.6f, 6.0f / decay));
    float prev = 0.f;
    for (int n = 0; n < len; ++n) {
        float t = (float)n / rate;
        float x = noise();
        float hp = x - prev; prev = x;                                // first difference = bright
        add(start + n, hp * std::exp(-t * decay) * gain);
    }
}

}  // namespace

extern "C" {

EMSCRIPTEN_KEEPALIVE int st_lanes() { return kLanes; }
EMSCRIPTEN_KEEPALIVE int st_steps() { return kSteps; }

EMSCRIPTEN_KEEPALIVE void st_set(int lane, int step, int v) {
    if (lane < 0 || lane >= kLanes || step < 0 || step >= kSteps) return;
    pattern[lane][step] = (uint8_t)std::clamp(v, 0, 2);
}

EMSCRIPTEN_KEEPALIVE int st_get(int lane, int step) {
    if (lane < 0 || lane >= kLanes || step < 0 || step >= kSteps) return 0;
    return pattern[lane][step];
}

EMSCRIPTEN_KEEPALIVE void st_set_bass_note(int semis) { bassNote = std::clamp(semis, -12, 12); }

// 0 Atlanta bounce, 1 Memphis, 2 Houston screwed, 3 empty. 2 = roll (1/32 for hats, flam for snare).
EMSCRIPTEN_KEEPALIVE void st_preset(int id) {
    static const char* presets[4][kLanes] = {
        {"1000001000100000", "0000100000001000", "0000000000001000", "1212101011121012", "0000000000000010"},
        {"1000000010100000", "0000100000001000", "0000100000001001", "1010101010101010", "0010000000100000"},
        {"1000000000000010", "0000000010000000", "0000000010000000", "1000100010001000", "0000001000000000"},
        {"0000000000000000", "0000000000000000", "0000000000000000", "0000000000000000", "0000000000000000"},
    };
    id = std::clamp(id, 0, 3);
    for (int l = 0; l < kLanes; ++l)
        for (int s = 0; s < kSteps; ++s) pattern[l][s] = (uint8_t)(presets[id][l][s] - '0');
}

// Renders one bar into the internal buffer and returns a pointer to it (length via st_length()).
EMSCRIPTEN_KEEPALIVE float* st_render(float bpm, int rate, float swing, float drive) {
    rate = std::clamp(rate, 8000, kMaxRate);
    bpm = std::clamp(bpm, 60.0f, 200.0f);
    swing = std::clamp(swing, 0.0f, 0.6f);
    drive = std::clamp(drive, 0.0f, 1.0f);
    const double stepLen = 60.0 / bpm / 4.0 * rate;
    barLength = std::min(kMaxBarSamples, (int)std::lround(stepLen * kSteps));
    std::memset(bar, 0, sizeof(float) * barLength);
    rng = 0x9E3779B9u;   // same noise every render, so edits don't shimmer

    for (int s = 0; s < kSteps; ++s) {
        int at = (int)(s * stepLen + ((s & 1) ? swing * stepLen * 0.5 : 0.0));
        int half = (int)(stepLen / 2);
        if (pattern[0][s]) kick808(at, rate, drive);
        if (pattern[1][s]) { snare(at, rate, 1.0f); if (pattern[1][s] == 2) snare(at + half, rate, 0.55f); }
        if (pattern[2][s]) clap(at, rate);
        if (pattern[3][s]) { hat(at, rate, 55.0f, 0.32f); if (pattern[3][s] == 2) hat(at + half, rate, 60.0f, 0.24f); }
        if (pattern[4][s]) hat(at, rate, 9.0f, 0.24f);
    }

    float peak = 0.f;
    for (int i = 0; i < barLength; ++i) {
        float x = bar[i];
        bar[i] = x / (1.0f + std::fabs(x) * 0.35f);      // gentle soft clip
        peak = std::max(peak, std::fabs(bar[i]));
    }
    if (peak > kCeiling) {
        float g = kCeiling / peak;
        for (int i = 0; i < barLength; ++i) bar[i] *= g;
    }
    return bar;
}

EMSCRIPTEN_KEEPALIVE int st_length() { return barLength; }

EMSCRIPTEN_KEEPALIVE uint8_t* st_freq_buffer() { return freqIn; }

// Paints the visualiser: a perspective "corridor" grid, mirrored neon bars from the analyser
// spectrum (freqIn[0..nfreq)), and a step ribbon. Returns the RGBA framebuffer (w*h*4).
EMSCRIPTEN_KEEPALIVE uint8_t* st_viz(int w, int h, int nfreq, int stepNow, float level) {
    w = std::clamp(w, 16, 960);
    h = std::clamp(h, 16, kMaxViz / w);
    nfreq = std::clamp(nfreq, 0, 1024);
    auto px = [&](int x, int y, float r, float g, float b, float a) {
        if (x < 0 || y < 0 || x >= w || y >= h) return;
        uint8_t* p = viz + 4 * (y * w + x);
        p[0] = (uint8_t)std::min(255.f, p[0] * (1 - a) + r * a);
        p[1] = (uint8_t)std::min(255.f, p[1] * (1 - a) + g * a);
        p[2] = (uint8_t)std::min(255.f, p[2] * (1 - a) + b * a);
        p[3] = 255;
    };
    // background: near-black with a violet floor glow
    for (int y = 0; y < h; ++y) {
        float fy = (float)y / h;
        uint8_t r = (uint8_t)(3 + 18 * fy * fy), g = (uint8_t)(2 + 6 * fy * fy), b = (uint8_t)(10 + 30 * fy * fy);
        for (int x = 0; x < w; ++x) { uint8_t* p = viz + 4 * (y * w + x); p[0] = r; p[1] = g; p[2] = b; p[3] = 255; }
    }
    const int horizon = h * 45 / 100, cx = w / 2;
    // corridor: horizontal lines bunching toward the horizon + rays to the vanishing point
    for (int k = 1; k < 14; ++k) {
        float z = (float)k / 14;
        int y = horizon + (int)((h - horizon) * z * z);
        for (int x = 0; x < w; ++x) px(x, y, 120, 70, 200, 0.18f + 0.25f * z);
    }
    for (int k = -8; k <= 8; ++k) {
        float xb = cx + k * (w / 8.0f);
        for (int y = horizon; y < h; ++y) {
            float t = (float)(y - horizon) / (h - horizon);
            px((int)(cx + (xb - cx) * t), y, 150, 90, 230, 0.22f * t);
        }
    }
    // mirrored spectrum bars
    const int bars = 48;
    const float bw = (float)w / bars;
    for (int i = 0; i < bars; ++i) {
        int lo = (int)(std::pow((float)i / bars, 2.0f) * nfreq * 0.7f);
        int hi = std::max(lo + 1, (int)(std::pow((float)(i + 1) / bars, 2.0f) * nfreq * 0.7f));
        float v = 0;
        for (int j = lo; j < hi && j < nfreq; ++j) v = std::max(v, (float)freqIn[j]);
        v = (v / 255.f) * (0.6f + 0.4f * level);
        int bh = (int)(v * horizon * 0.95f);
        float hue = (float)i / bars;            // pink → violet across the band
        float r = 255, g = 70 + 40 * hue, b = 200 + 55 * hue;
        int x0 = (int)(i * bw) + 1, x1 = (int)((i + 1) * bw) - 1;
        for (int x = x0; x < x1; ++x) {
            for (int y = 0; y < bh; ++y) {
                float a = 0.55f + 0.45f * (1.0f - (float)y / std::max(1, bh));
                px(x, horizon - y, r, g, b, a);
                px(x, horizon + y / 3, r, g, b, a * 0.25f);   // reflection on the floor
            }
            px(x, horizon - bh - 1, 255, 241, 184, 0.9f);     // chrome cap
        }
    }
    // step ribbon along the bottom
    const float sw = (float)w / kSteps;
    for (int s = 0; s < kSteps; ++s) {
        bool hit = false;
        for (int l = 0; l < kLanes; ++l) hit = hit || pattern[l][s];
        bool now = s == stepNow;
        for (int x = (int)(s * sw) + 2; x < (int)((s + 1) * sw) - 2; ++x)
            for (int y = h - 8; y < h - 3; ++y)
                px(x, y, now ? 255 : (hit ? 255 : 80), now ? 241 : (hit ? 92 : 60), now ? 184 : (hit ? 219 : 110), now ? 1.f : 0.8f);
    }
    return viz;
}

}  // extern "C"
