import SwiftUI

@main
struct SkimeProApp: App {
    var body: some Scene { WindowGroup { StageView() } }
}

struct StageView: View {
    @Environment(\.colorScheme) private var scheme
    @ScaledMetric(relativeTo: .largeTitle) private var titleSize = Tokens.typeTitle1
    var body: some View {
        let dark = scheme == .dark
        ScrollView {
            VStack(alignment: .leading, spacing: Tokens.space24) {
                HStack(spacing: Tokens.space12) {
                    ApertureMark()
                        .frame(width: Tokens.space40, height: Tokens.space40)
                        .accessibilityHidden(true)
                    Text("SkimePro").font(.headline)
                }
                Text("Stage").font(.system(size: titleSize, weight: .semibold))
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier("stageTitle")
                VStack(alignment: .leading, spacing: Tokens.space12) {
                    Text("Your stage is empty").font(.title2.weight(.semibold))
                    Text("Your stage, in your pocket.")
                        .foregroundStyle(Tokens.textSecondary(dark))
                }
                .padding(Tokens.space24)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Tokens.bgRaised(dark), in: RoundedRectangle(cornerRadius: Tokens.radiusCard))
            }
            .padding(Tokens.phoneMargin)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .foregroundStyle(Tokens.textPrimary(dark))
        .background(Tokens.bgBase(dark).ignoresSafeArea())
    }
}

private struct ApertureMark: View {
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        let dark = scheme == .dark
        ZStack {
            ForEach(0..<6) { blade in
                Capsule()
                    .fill([Tokens.accentPrimary(dark), Tokens.accentPro(dark), Tokens.accentWarm(dark)][blade % 3])
                    .frame(width: Tokens.space8, height: Tokens.space20)
                    .rotationEffect(.degrees(32))
                    .offset(y: -Tokens.space8)
                    .rotationEffect(.degrees(Double(blade) * 60))
            }
            Circle().strokeBorder(Tokens.metalTitanium(dark), lineWidth: 1)
        }
    }
}
