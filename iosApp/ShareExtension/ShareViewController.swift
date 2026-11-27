import UIKit
import UniformTypeIdentifiers

final class ShareViewController: UIViewController {
    private let statusLabel: UILabel = {
        let label = UILabel()
        label.text = "Передача в flux…"
        label.font = .systemFont(ofSize: 16, weight: .semibold)
        label.textColor = .label
        label.textAlignment = .center
        label.translatesAutoresizingMaskIntoConstraints = false
        return label
    }()

    private let spinner: UIActivityIndicatorView = {
        let v = UIActivityIndicatorView(style: .medium)
        v.translatesAutoresizingMaskIntoConstraints = false
        v.startAnimating()
        return v
    }()

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground

        let card = UIView()
        card.backgroundColor = .secondarySystemBackground
        card.layer.cornerRadius = 18
        card.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(card)
        card.addSubview(spinner)
        card.addSubview(statusLabel)

        NSLayoutConstraint.activate([
            card.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            card.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            card.widthAnchor.constraint(equalToConstant: 240),
            card.heightAnchor.constraint(equalToConstant: 112),
            spinner.centerXAnchor.constraint(equalTo: card.centerXAnchor),
            spinner.topAnchor.constraint(equalTo: card.topAnchor, constant: 24),
            statusLabel.topAnchor.constraint(equalTo: spinner.bottomAnchor, constant: 14),
            statusLabel.leadingAnchor.constraint(equalTo: card.leadingAnchor, constant: 12),
            statusLabel.trailingAnchor.constraint(equalTo: card.trailingAnchor, constant: 12)
        ])

        extractAndForwardToFlux()
    }

    private func extractAndForwardToFlux() {
        let items = (extensionContext?.inputItems as? [NSExtensionItem]) ?? []
        let providers = items.flatMap { $0.attachments ?? [] }
        guard !providers.isEmpty else {
            finishExtension()
            return
        }

        var sharedText = ""
        var sharedUrl = ""
        var imageData: Data? = nil
        var fileData: Data? = nil
        var fileName = ""
        var mimeType = "application/octet-stream"

        let group = DispatchGroup()

        for provider in providers {
            if provider.hasItemConformingToTypeIdentifier(UTType.image.identifier), imageData == nil {
                group.enter()
                provider.loadItem(forTypeIdentifier: UTType.image.identifier, options: nil) { item, _ in
                    defer { group.leave() }
                    if let url = item as? URL {
                        if let img = UIImage(contentsOfFile: url.path) {
                            imageData = img.jpegData(compressionQuality: 0.85)
                        } else {
                            imageData = try? Data(contentsOf: url)
                        }
                        if fileName.isEmpty { fileName = url.lastPathComponent }
                        mimeType = "image/jpeg"
                    } else if let img = item as? UIImage {
                        imageData = img.jpegData(compressionQuality: 0.85)
                        fileName = "shared_photo.jpg"
                        mimeType = "image/jpeg"
                    } else if let data = item as? Data {
                        imageData = data
                        fileName = "shared_photo.jpg"
                        mimeType = "image/jpeg"
                    }
                }
            } else if provider.hasItemConformingToTypeIdentifier(UTType.url.identifier), sharedUrl.isEmpty {
                group.enter()
                provider.loadItem(forTypeIdentifier: UTType.url.identifier, options: nil) { item, _ in
                    defer { group.leave() }
                    if let url = item as? URL {
                        if url.isFileURL {
                            if let data = try? Data(contentsOf: url), data.count <= 20 * 1024 * 1024 {
                                fileData = data
                                fileName = url.lastPathComponent
                                let ext = url.pathExtension
                                mimeType = (!ext.isEmpty ? UTType(filenameExtension: ext)?.preferredMIMEType : nil) ?? "application/octet-stream"
                            }
                        } else {
                            sharedUrl = url.absoluteString
                        }
                    }
                }
            } else if provider.hasItemConformingToTypeIdentifier(UTType.plainText.identifier), sharedText.isEmpty {
                group.enter()
                provider.loadItem(forTypeIdentifier: UTType.plainText.identifier, options: nil) { item, _ in
                    defer { group.leave() }
                    if let str = item as? String {
                        sharedText = str
                    }
                }
            } else if provider.hasItemConformingToTypeIdentifier(UTType.fileURL.identifier), fileData == nil {
                group.enter()
                provider.loadItem(forTypeIdentifier: UTType.fileURL.identifier, options: nil) { item, _ in
                    defer { group.leave() }
                    if let url = item as? URL, let data = try? Data(contentsOf: url), data.count <= 20 * 1024 * 1024 {
                        fileData = data
                        fileName = url.lastPathComponent
                        let ext = url.pathExtension
                        mimeType = (!ext.isEmpty ? UTType(filenameExtension: ext)?.preferredMIMEType : nil) ?? "application/octet-stream"
                    }
                }
            }
        }

        group.notify(queue: .main) { [weak self] in
            guard let self else { return }
            var payload: [String: Any] = [
                "text": sharedText,
                "url": sharedUrl,
                "fileName": fileName,
                "mimeType": mimeType
            ]
            if let img = imageData, img.count <= 12 * 1024 * 1024 {
                payload["imageBase64"] = img.base64EncodedString()
            }
            if let fData = fileData, fData.count <= 12 * 1024 * 1024 {
                payload["fileBase64"] = fData.base64EncodedString()
            }
            if let jsonData = try? JSONSerialization.data(withJSONObject: payload, options: []) {
                UIPasteboard.general.setData(jsonData, forPasteboardType: "ru.flux.share.payload")
            }

            var comps = URLComponents()
            comps.scheme = "flux"
            comps.host = "share"
            var qItems: [URLQueryItem] = [URLQueryItem(name: "source", value: "ext")]
            if !sharedText.isEmpty && sharedText.count <= 1200 {
                qItems.append(URLQueryItem(name: "text", value: sharedText))
            }
            if !sharedUrl.isEmpty && sharedUrl.count <= 1200 {
                qItems.append(URLQueryItem(name: "url", value: sharedUrl))
            }
            comps.queryItems = qItems
            if let targetUrl = comps.url {
                self.openHostApp(url: targetUrl)
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                self.finishExtension()
            }
        }
    }

    private func openHostApp(url: URL) {
        var responder: UIResponder? = self
        let selector = sel_registerName("openURL:")
        while let current = responder {
            if current.responds(to: selector) {
                _ = current.perform(selector, with: url)
                return
            }
            responder = current.next
        }
    }

    private func finishExtension() {
        extensionContext?.completeRequest(returningItems: nil, completionHandler: nil)
    }
}
