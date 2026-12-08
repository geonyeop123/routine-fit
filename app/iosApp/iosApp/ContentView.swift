import UIKit
import SwiftUI
import Shared

// 서버 주소. Config.xcconfig의 API_BASE_URL이 Info.plist의 RFApiBaseUrl로 들어온다.
private let apiBaseUrl: String = {
    guard let value = Bundle.main.object(forInfoDictionaryKey: "RFApiBaseUrl") as? String, !value.isEmpty else {
        fatalError("Info.plist에 RFApiBaseUrl이 없다")
    }
    return value
}()

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(baseUrl: apiBaseUrl)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        ComposeView()
                .ignoresSafeArea()
    }
}
