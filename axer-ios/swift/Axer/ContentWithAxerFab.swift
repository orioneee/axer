import SwiftUI
#if AXER_ENABLED
import AxerCore
#endif

/// The app's content with a floating button over it that opens Axer. The button can be dragged.
///
///     WindowGroup {
///         ContentWithAxerFab { ContentView() }
///     }
///
/// In Release builds this is just the content.
public struct ContentWithAxerFab<Content: View>: View {
    private let showFAB: Bool
    private let content: Content

    public init(showFAB: Bool = true, @ViewBuilder content: () -> Content) {
        self.showFAB = showFAB
        self.content = content()
    }

    public var body: some View {
        #if AXER_ENABLED
        ZStack {
            content
            if showFAB {
                AxerFab().ignoresSafeArea(.keyboard)
            }
        }
        #else
        content
        #endif
    }
}

#if AXER_ENABLED
/// Fills its container; only the button itself takes touches.
private struct AxerFab: View {
    private static let logo = Bundle(for: AxerBridge.self)
        .path(
            forResource: "logo_circle", ofType: "png",
            inDirectory: "composeResources/io.github.orioneee.axer.generated.resources/drawable"
        )
        .flatMap(UIImage.init(contentsOfFile:))

    @State private var position = FabRange.start
    // Resets itself when the system cancels the drag.
    @GestureState private var drag = CGSize.zero

    var body: some View {
        GeometryReader { geometry in
            let range = FabRange(container: geometry.size)
            button
                .offset(range.offset(of: range.move(position, by: drag)))
                .gesture(
                    // Global: the button's own coordinates move along with it.
                    DragGesture(minimumDistance: 8, coordinateSpace: .global)
                        .updating($drag) { value, drag, _ in drag = value.translation }
                        .onEnded { position = range.move(position, by: $0.translation) }
                )
        }
        .padding(8)
    }

    private var button: some View {
        Group {
            if let logo = Self.logo {
                Image(uiImage: logo).resizable()
            } else {
                Image(systemName: "ladybug.circle.fill").resizable()
            }
        }
        .frame(width: FabRange.buttonSize, height: FabRange.buttonSize)
        .contentShape(Circle())
        .onTapGesture { Axer.open() }
        .accessibilityElement()
        .accessibilityLabel("Open Axer")
        .accessibilityAddTraits(.isButton)
    }
}

/// How far the button can move in its container. Its position is a share of that, from 0 to 1, so a button
/// at an edge stays there when the screen rotates.
struct FabRange {
    static let buttonSize: CGFloat = 56
    static let start = UnitPoint(x: 1, y: 0.28)

    let width: CGFloat
    let height: CGFloat

    init(container: CGSize) {
        width = max(0, container.width - Self.buttonSize)
        height = max(0, container.height - Self.buttonSize)
    }

    func offset(of position: UnitPoint) -> CGSize {
        CGSize(width: position.x * width, height: position.y * height)
    }

    func move(_ position: UnitPoint, by translation: CGSize) -> UnitPoint {
        func moved(_ share: CGFloat, _ distance: CGFloat, _ range: CGFloat) -> CGFloat {
            range > 0 ? min(max(0, share + distance / range), 1) : share
        }
        return UnitPoint(x: moved(position.x, translation.width, width), y: moved(position.y, translation.height, height))
    }
}
#endif
