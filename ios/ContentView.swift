import SwiftUI

struct ContentView: View {
    @EnvironmentObject private var vpn: VPNModel

    var body: some View {
        ZStack {
            Color(red: 0.063, green: 0.078, blue: 0.094)
                .ignoresSafeArea()

            VStack(spacing: 14) {
                Logo()
                    .frame(width: 104, height: 104)
                    .padding(.bottom, 8)

                Text("ÖzgürNet")
                    .font(.system(size: 34, weight: .bold))
                    .foregroundColor(.white)

                Text("Açık internet, tek dokunuş")
                    .font(.system(size: 14))
                    .foregroundColor(Color(white: 0.62))

                Text(vpn.status)
                    .font(.system(size: 18, weight: .bold))
                    .foregroundColor(vpn.isOn ? Color(red: 0.49, green: 0.91, blue: 0.77) : Color(white: 0.81))
                    .padding(.top, 18)
                    .padding(.bottom, 22)

                Button(action: { vpn.toggle() }) {
                    Text(vpn.isOn ? "KAPAT" : "AÇ")
                        .font(.system(size: 24, weight: .heavy))
                        .foregroundColor(.white)
                        .frame(width: 170, height: 170)
                        .background(
                            Circle()
                                .fill(vpn.isOn ? Color(red: 0.18, green: 0.49, blue: 0.36)
                                               : Color(red: 0.12, green: 0.53, blue: 0.66))
                        )
                        .overlay(
                            Circle()
                                .stroke(vpn.isOn ? Color(red: 0.49, green: 0.91, blue: 0.77)
                                                 : Color(red: 0.50, green: 0.86, blue: 0.95),
                                        lineWidth: 5)
                        )
                        .shadow(radius: 14)
                }
                .buttonStyle(.plain)

                if let warning = vpn.warning {
                    Text(warning)
                        .font(.system(size: 11))
                        .foregroundColor(.orange)
                        .multilineTextAlignment(.center)
                        .padding(.top, 16)
                        .padding(.horizontal)
                }

                Spacer()

                Text("Yerel proxy · Sunucu yok · v2.0")
                    .font(.system(size: 10))
                    .foregroundColor(Color(white: 0.38))
                    .padding(.bottom, 18)
            }
            .padding(.horizontal, 24)
        }
    }
}

private struct Logo: View {
    var body: some View {
        GeometryReader { g in
            let s = min(g.size.width, g.size.height)
            ZStack {
                Circle()
                    .fill(Color(red: 0.07, green: 0.20, blue: 0.29))
                Path { p in
                    p.move(to: CGPoint(x: s * 0.50, y: s * 0.17))
                    p.addLine(to: CGPoint(x: s * 0.76, y: s * 0.28))
                    p.addLine(to: CGPoint(x: s * 0.76, y: s * 0.50))
                    p.addCurve(to: CGPoint(x: s * 0.50, y: s * 0.89),
                               control1: CGPoint(x: s * 0.76, y: s * 0.68),
                               control2: CGPoint(x: s * 0.64, y: s * 0.82))
                    p.addCurve(to: CGPoint(x: s * 0.24, y: s * 0.50),
                               control1: CGPoint(x: s * 0.36, y: s * 0.82),
                               control2: CGPoint(x: s * 0.24, y: s * 0.68))
                    p.addLine(to: CGPoint(x: s * 0.24, y: s * 0.28))
                    p.closeSubpath()
                }
                .fill(Color(red: 0.12, green: 0.53, blue: 0.66))
                Path { p in
                    p.move(to: CGPoint(x: s * 0.43, y: s * 0.39))
                    p.addCurve(to: CGPoint(x: s * 0.43, y: s * 0.65),
                               control1: CGPoint(x: s * 0.35, y: s * 0.47),
                               control2: CGPoint(x: s * 0.35, y: s * 0.57))
                    p.move(to: CGPoint(x: s * 0.57, y: s * 0.39))
                    p.addCurve(to: CGPoint(x: s * 0.57, y: s * 0.65),
                               control1: CGPoint(x: s * 0.65, y: s * 0.47),
                               control2: CGPoint(x: s * 0.65, y: s * 0.57))
                    p.move(to: CGPoint(x: s * 0.50, y: s * 0.43))
                    p.addCurve(to: CGPoint(x: s * 0.50, y: s * 0.61),
                               control1: CGPoint(x: s * 0.45, y: s * 0.48),
                               control2: CGPoint(x: s * 0.45, y: s * 0.56))
                    p.move(to: CGPoint(x: s * 0.50, y: s * 0.61))
                    p.addCurve(to: CGPoint(x: s * 0.50, y: s * 0.43),
                               control1: CGPoint(x: s * 0.55, y: s * 0.56),
                               control2: CGPoint(x: s * 0.55, y: s * 0.48))
                }
                .stroke(Color.white, lineWidth: max(2, s * 0.028))
                Circle()
                    .fill(.white)
                    .frame(width: s * 0.06, height: s * 0.06)
                    .offset(y: s * 0.02)
            }
        }
    }
}
