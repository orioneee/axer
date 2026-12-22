import ComposeApp
import CoreLocation
import MapboxMaps
import UIKit

final class SampleMapFactory: NativeMapFactory {
    private static let installAxer: Void = AxerMapboxInterceptor.install()

    func create(accessToken: String) -> NativeMap {
        MapboxOptions.accessToken = accessToken
        _ = Self.installAxer
        return SampleMap()
    }
}

final class SampleMap: NativeMap {
    private let mapView: MapView
    private var isLoaded = false
    private var visible: Set<String> = []

    var view: UIView { mapView }

    init() {
        let camera = CameraOptions(
            center: CLLocationCoordinate2D(
                latitude: MapScreenKt.MAP_LATITUDE,
                longitude: MapScreenKt.MAP_LONGITUDE
            ),
            zoom: MapScreenKt.MAP_ZOOM
        )
        mapView = MapView(
            frame: .zero,
            mapInitOptions: MapInitOptions(cameraOptions: camera, styleURI: nil)
        )
        mapView.mapboxMap.loadStyle(MapScreenKt.mapStyle) { [weak self] error in
            guard let self, error == nil else { return }
            self.isLoaded = true
            self.apply()
        }
    }

    func showLayers(visible: Set<String>) {
        self.visible = visible
        apply()
    }

    private func apply() {
        guard isLoaded else { return }
        for layer in MapScreenKt.mapLayers {
            try? mapView.mapboxMap.setLayerProperty(
                for: layer,
                property: "visibility",
                value: visible.contains(layer) ? "visible" : "none"
            )
        }
    }
}
