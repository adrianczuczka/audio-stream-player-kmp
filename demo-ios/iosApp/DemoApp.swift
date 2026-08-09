import DemoShared
import SwiftUI

@main
struct DemoApp: App {
    var body: some Scene {
        WindowGroup {
            DemoScreen()
                .tint(Color(red: 0, green: 0.41, blue: 0.43))
        }
    }
}

/// Bridges the shared engine's state stream into SwiftUI observation.
@Observable
final class DemoModel {
    let engine = DemoEngine()
    var ui: DemoUiState?

    init() {
        engine.watch { [weak self] state in
            self?.ui = state
        }
    }
}

struct DemoScreen: View {
    @State private var model = DemoModel()
    @State private var jitter = true
    @State private var volume = 1.0

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("audio-stream-player")
                .font(.title2.bold())
            Text("iOS · SwiftUI")
                .font(.caption)
                .foregroundStyle(.secondary)
                .padding(.bottom, 16)

            if let ui = model.ui {
                HStack {
                    Text(ui.stateName.lowercased())
                        .font(.callout.weight(.medium))
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(.tint.opacity(0.15), in: RoundedRectangle(cornerRadius: 8))
                    Spacer()
                    Text(String(format: "buffered: %.2fs", Double(ui.bufferedMs) / 1000))
                    Spacer()
                    Text("underruns: \(ui.underruns)")
                }
                .padding(.bottom, 8)

                BufferWave(amplitude: min(Double(ui.bufferedMs) / 300, 1))
                    .padding(.bottom, 16)

                HStack(spacing: 8) {
                    Button {
                        model.engine.streamUtterance()
                    } label: {
                        Text("Stream utterance").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .disabled(ui.streaming)

                    Button(ui.stateName == "PLAYING" ? "Pause" : "Resume") {
                        if ui.stateName == "PLAYING" {
                            model.engine.pause()
                        } else {
                            model.engine.resume()
                        }
                    }
                    .buttonStyle(.bordered)
                    .disabled(ui.stateName == "IDLE")

                    Button("Stop") {
                        model.engine.stop()
                    }
                    .buttonStyle(.bordered)
                    .disabled(ui.stateName == "IDLE")
                }
                .padding(.bottom, 4)

                Toggle("Simulate network jitter", isOn: $jitter)
                    .onChange(of: jitter) {
                        model.engine.jitterEnabled = jitter
                    }
                    .padding(.vertical, 4)

                HStack {
                    Text("Volume")
                    Slider(value: $volume, in: 0...1)
                        .onChange(of: volume) {
                            model.engine.setVolume(volume: Float(volume))
                        }
                }

                Divider()
                    .padding(.vertical, 8)

                ScrollView {
                    VStack(alignment: .leading, spacing: 3) {
                        ForEach(Array(ui.log.enumerated()), id: \.offset) { _, line in
                            Text(line)
                                .font(.system(size: 12, design: .monospaced))
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
            }

            Spacer(minLength: 0)
        }
        .padding(16)
    }
}

/// Buffered-audio gauge drawn as a travelling wave: flat when the buffer is
/// empty, full height at 300ms buffered.
struct BufferWave: View {
    var amplitude: Double

    var body: some View {
        TimelineView(.animation) { context in
            Canvas { ctx, size in
                let phase = context.date.timeIntervalSinceReferenceDate
                    .truncatingRemainder(dividingBy: 1.4) / 1.4
                let mid = size.height / 2
                let maxAmp = size.height / 2 - 4

                func wave(_ amp: Double, _ phaseOffset: Double, _ opacity: Double, _ lineWidth: Double) {
                    var path = Path()
                    var x = 0.0
                    while x <= size.width {
                        let t = x / size.width
                        // Taper toward the edges so the wave fades out at both ends.
                        let taper = sin(.pi * t)
                        let y = mid + amp * maxAmp * taper * sin(2 * .pi * (2.5 * t - phase) + phaseOffset)
                        if x == 0 {
                            path.move(to: CGPoint(x: x, y: y))
                        } else {
                            path.addLine(to: CGPoint(x: x, y: y))
                        }
                        x += 2
                    }
                    ctx.stroke(
                        path,
                        with: .color(Color(red: 0, green: 0.41, blue: 0.43).opacity(opacity)),
                        style: StrokeStyle(lineWidth: lineWidth, lineCap: .round)
                    )
                }

                wave(amplitude, 0, 1, 2.5)
                wave(amplitude * 0.6, .pi / 2, 0.35, 2)
            }
        }
        .frame(height: 48)
    }
}
