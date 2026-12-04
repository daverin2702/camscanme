import SwiftUI

enum ToolID: String, CaseIterable, Identifiable {
    case scan, pdfTools, importImage, importFile, idCard, sign, qr, all
    case extractText, idPhoto, formula, translate, book, slide, whiteboard, timestamp
    case toWord, toExcel, toPPT, pdfToImg, pdfToLong
    case watermark, smartErase, removeMarks, restorePhoto, merge, split, reorder, lock, compress
    case solver, count, print

    var id: String { rawValue }

    var label: String {
        switch self {
        case .scan: return "Scan"
        case .pdfTools: return "Alat PDF"
        case .importImage: return "Impor Gambar"
        case .importFile: return "Impor File"
        case .idCard: return "Kartu ID"
        case .sign: return "Tanda tangani"
        case .qr: return "Scan Kode QR"
        case .all: return "Semua"
        case .extractText: return "Ekstrak Teks"
        case .idPhoto: return "Pas Foto"
        case .formula: return "Rumus"
        case .translate: return "Penerjemahan foto"
        case .book: return "Buku"
        case .slide: return "Slide"
        case .whiteboard: return "Papan Tulis"
        case .timestamp: return "Stempel waktu"
        case .toWord: return "Ke Word"
        case .toExcel: return "Ke Excel"
        case .toPPT: return "Ke PPT"
        case .pdfToImg: return "PDF ke Gambar"
        case .pdfToLong: return "PDF ke Gambar Panjang"
        case .watermark: return "Tambah Tanda Air"
        case .smartErase: return "Hapus Cerdas"
        case .removeMarks: return "Hapus Penanda"
        case .restorePhoto: return "Pulihkan Foto"
        case .merge: return "Gabungkan File"
        case .split: return "Pisah Halaman PDF"
        case .reorder: return "Urutkan Ulang Halaman"
        case .lock: return "Kunci"
        case .compress: return "Kompres"
        case .solver: return "Solver"
        case .count: return "CountCam"
        case .print: return "Cetak"
        }
    }

    var symbol: String {
        switch self {
        case .scan: return "doc.viewfinder"
        case .pdfTools: return "doc.richtext"
        case .importImage: return "photo"
        case .importFile: return "folder"
        case .idCard: return "person.text.rectangle"
        case .sign: return "signature"
        case .qr: return "qrcode.viewfinder"
        case .all: return "square.grid.2x2"
        case .extractText: return "text.viewfinder"
        case .idPhoto: return "person.crop.square"
        case .formula: return "function"
        case .translate: return "character.bubble"
        case .book: return "book"
        case .slide: return "play.rectangle"
        case .whiteboard: return "rectangle.on.rectangle"
        case .timestamp: return "clock"
        case .toWord, .toExcel, .toPPT: return "doc"
        case .pdfToImg: return "photo.on.rectangle"
        case .pdfToLong: return "rectangle.split.1x2"
        case .watermark: return "drop"
        case .smartErase: return "wand.and.stars"
        case .removeMarks: return "scribble"
        case .restorePhoto: return "face.smiling"
        case .merge: return "square.stack.3d.up"
        case .split: return "scissors"
        case .reorder: return "arrow.up.arrow.down"
        case .lock: return "lock"
        case .compress: return "arrow.down.right.and.arrow.up.left"
        case .solver: return "sparkles"
        case .count: return "number"
        case .print: return "printer"
        }
    }

    var tint: Color {
        switch self {
        case .pdfTools, .restorePhoto: return .toolRed
        case .importImage, .importFile, .all, .idPhoto, .translate, .timestamp, .toWord, .watermark,
             .removeMarks, .split, .reorder, .compress: return .toolBlue
        case .slide, .toPPT: return .toolOrange
        case .toExcel, .smartErase, .lock: return .toolGreen
        case .book, .whiteboard, .pdfToLong, .merge, .count: return .toolSky
        default: return .toolTeal
        }
    }

    var letter: String? {
        switch self {
        case .toWord: return "W"
        case .toExcel: return "X"
        case .toPPT: return "P"
        default: return nil
        }
    }

    /// Alat yang bekerja pada dokumen yang sudah ada (perlu memilih dokumen dulu).
    var needsDoc: Bool {
        switch self {
        case .sign, .smartErase, .toWord, .toExcel, .toPPT, .pdfToImg, .pdfToLong, .watermark, .removeMarks,
             .split, .reorder, .lock, .compress, .print, .merge: return true
        default: return false
        }
    }
}

struct ToolSection: Identifiable {
    let title: String
    let tools: [ToolID]
    var id: String { title }
}

let toolSections: [ToolSection] = [
    ToolSection(title: "Scan", tools: [.idCard, .extractText, .idPhoto, .formula, .translate, .book, .slide, .whiteboard, .timestamp]),
    ToolSection(title: "Impor", tools: [.importImage, .importFile]),
    ToolSection(title: "Edit", tools: [.sign, .watermark, .smartErase, .removeMarks, .restorePhoto, .merge, .split, .reorder, .lock, .compress]),
]

let homeTools: [ToolID] = [.scan, .pdfTools, .importImage, .importFile, .idCard, .sign, .qr, .all]
