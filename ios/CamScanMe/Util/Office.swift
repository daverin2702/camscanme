import Foundation
import CoreGraphics

/// Penulis ZIP sederhana (metode simpan/tanpa kompresi) untuk file Office.
struct ZipWriter {
    private var data = Data()
    private var central = Data()
    private var count: UInt16 = 0

    private static let crcTable: [UInt32] = (0..<256).map { n -> UInt32 in
        var c = UInt32(n)
        for _ in 0..<8 { c = (c & 1) != 0 ? 0xEDB88320 ^ (c >> 1) : c >> 1 }
        return c
    }

    static func crc32(_ d: Data) -> UInt32 {
        var c: UInt32 = 0xFFFF_FFFF
        for b in d { c = crcTable[Int((c ^ UInt32(b)) & 0xFF)] ^ (c >> 8) }
        return c ^ 0xFFFF_FFFF
    }

    private static func le16(_ v: UInt16) -> Data { Data([UInt8(v & 0xff), UInt8(v >> 8)]) }
    private static func le32(_ v: UInt32) -> Data { Data([UInt8(v & 0xff), UInt8((v >> 8) & 0xff), UInt8((v >> 16) & 0xff), UInt8(v >> 24)]) }

    mutating func add(_ name: String, _ content: Data) {
        let nameData = Data(name.utf8)
        let crc = Self.crc32(content)
        let size = UInt32(content.count)
        let offset = UInt32(data.count)
        var local = Data()
        local += Self.le32(0x04034b50); local += Self.le16(20); local += Self.le16(0x0800); local += Self.le16(0)
        local += Self.le16(0); local += Self.le16(0x21)
        local += Self.le32(crc); local += Self.le32(size); local += Self.le32(size)
        local += Self.le16(UInt16(nameData.count)); local += Self.le16(0)
        data += local; data += nameData; data += content
        var c = Data()
        c += Self.le32(0x02014b50); c += Self.le16(20); c += Self.le16(20); c += Self.le16(0x0800); c += Self.le16(0)
        c += Self.le16(0); c += Self.le16(0x21)
        c += Self.le32(crc); c += Self.le32(size); c += Self.le32(size)
        c += Self.le16(UInt16(nameData.count)); c += Self.le16(0); c += Self.le16(0); c += Self.le16(0); c += Self.le16(0)
        c += Self.le32(0); c += Self.le32(offset)
        central += c; central += nameData
        count += 1
    }

    mutating func add(_ name: String, _ text: String) { add(name, Data(text.utf8)) }

    func finish() -> Data {
        var out = data
        let cdOffset = UInt32(out.count)
        out += central
        out += Self.le32(0x06054b50); out += Self.le16(0); out += Self.le16(0)
        out += Self.le16(count); out += Self.le16(count)
        out += Self.le32(UInt32(central.count)); out += Self.le32(cdOffset); out += Self.le16(0)
        return out
    }
}

/// Word (.docx), Excel (.xlsx), PowerPoint (.pptx) tanpa pustaka tambahan.
enum Office {
    private static let xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"

    static func esc(_ s: String) -> String {
        var r = ""
        for ch in s.unicodeScalars {
            switch ch {
            case "&": r += "&amp;"
            case "<": r += "&lt;"
            case ">": r += "&gt;"
            case "\"": r += "&quot;"
            default: if ch.value >= 0x20 || ch == "\t" { r.unicodeScalars.append(ch) }
            }
        }
        return r
    }

    static func docx(pages: [String], title: String? = nil) -> Data {
        var z = ZipWriter()
        z.add("[Content_Types].xml", xml + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/><Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/></Types>")
        z.add("_rels/.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>")
        z.add("word/_rels/document.xml.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
        z.add("word/styles.xml", xml + "<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/><w:sz w:val=\"22\"/><w:szCs w:val=\"22\"/><w:lang w:val=\"id-ID\"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"120\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults><w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style><w:style w:type=\"paragraph\" w:styleId=\"Title\"><w:name w:val=\"Title\"/><w:basedOn w:val=\"Normal\"/><w:rPr><w:b/><w:sz w:val=\"32\"/></w:rPr></w:style></w:styles>")
        var body = ""
        if let title, !title.isEmpty {
            body += "<w:p><w:pPr><w:pStyle w:val=\"Title\"/></w:pPr><w:r><w:t xml:space=\"preserve\">\(esc(title))</w:t></w:r></w:p>"
        }
        for (i, page) in pages.enumerated() {
            for line in page.components(separatedBy: "\n") {
                body += "<w:p><w:r><w:t xml:space=\"preserve\">\(esc(line))</w:t></w:r></w:p>"
            }
            if i < pages.count - 1 { body += "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>" }
        }
        z.add("word/document.xml", xml + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><w:body>" + body + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1134\" w:right=\"1134\" w:bottom=\"1134\" w:left=\"1134\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>")
        return z.finish()
    }

    private static func colName(_ c: Int) -> String {
        var n = c + 1, s = ""
        while n > 0 { let m = (n - 1) % 26; s = String(UnicodeScalar(65 + m)!) + s; n = (n - 1) / 26 }
        return s
    }

    static func xlsx(sheets: [(String, [[String]])]) -> Data {
        var z = ZipWriter()
        var ct = xml + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
        for i in sheets.indices {
            ct += "<Override PartName=\"/xl/worksheets/sheet\(i + 1).xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
        }
        ct += "</Types>"
        z.add("[Content_Types].xml", ct)
        z.add("_rels/.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
        var wb = xml + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>"
        var rels = xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
        for (i, s) in sheets.enumerated() {
            var name = s.0.components(separatedBy: CharacterSet(charactersIn: "\\/?*[]:")).joined(separator: " ")
            if name.count > 31 { name = String(name.prefix(31)) }
            wb += "<sheet name=\"\(esc(name))\" sheetId=\"\(i + 1)\" r:id=\"rId\(i + 1)\"/>"
            rels += "<Relationship Id=\"rId\(i + 1)\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet\(i + 1).xml\"/>"
        }
        wb += "</sheets></workbook>"
        rels += "<Relationship Id=\"rId\(sheets.count + 1)\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>"
        z.add("xl/workbook.xml", wb)
        z.add("xl/_rels/workbook.xml.rels", rels)
        z.add("xl/styles.xml", xml + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/></cellXfs></styleSheet>")
        let num = try? NSRegularExpression(pattern: "^-?\\d{1,15}(\\.\\d+)?$")
        for (i, s) in sheets.enumerated() {
            let maxCols = max(1, s.1.map { $0.count }.max() ?? 1)
            var sh = xml + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><cols><col min=\"1\" max=\"\(maxCols)\" width=\"22\" customWidth=\"1\"/></cols><sheetData>"
            for (r, row) in s.1.enumerated() {
                sh += "<row r=\"\(r + 1)\">"
                for (c, raw) in row.enumerated() {
                    let v = raw.trimmingCharacters(in: .whitespaces)
                    if v.isEmpty { continue }
                    let ref = colName(c) + "\(r + 1)"
                    let isNum = num?.firstMatch(in: v, range: NSRange(v.startIndex..., in: v)) != nil
                    if isNum { sh += "<c r=\"\(ref)\"><v>\(v)</v></c>" }
                    else { sh += "<c r=\"\(ref)\" t=\"inlineStr\"><is><t xml:space=\"preserve\">\(esc(v))</t></is></c>" }
                }
                sh += "</row>"
            }
            sh += "</sheetData></worksheet>"
            z.add("xl/worksheets/sheet\(i + 1).xml", sh)
        }
        return z.finish()
    }

    private static let nsP = " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\""
    private static let emptyTree = "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>"

    static func pptx(jpegs: [Data], sizes: [CGSize]) -> Data {
        let n = jpegs.count
        let cx: Int64 = 9_144_000
        let s0 = sizes.first ?? CGSize(width: 4, height: 3)
        var cy = Int64(Double(cx) * Double(max(1, s0.height)) / Double(max(1, s0.width)))
        cy = max(cx * 4 / 10, min(cx * 16 / 10, cy))
        var z = ZipWriter()
        var ct = xml + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/><Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/><Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/><Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/><Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>"
        for i in 0..<n { ct += "<Override PartName=\"/ppt/slides/slide\(i + 1).xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>" }
        ct += "</Types>"
        z.add("[Content_Types].xml", ct)
        z.add("_rels/.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"ppt/presentation.xml\"/></Relationships>")
        var ids = "", prels = xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"theme/theme1.xml\"/>"
        for i in 0..<n {
            ids += "<p:sldId id=\"\(256 + i)\" r:id=\"rId\(i + 3)\"/>"
            prels += "<Relationship Id=\"rId\(i + 3)\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide\(i + 1).xml\"/>"
        }
        prels += "</Relationships>"
        z.add("ppt/presentation.xml", xml + "<p:presentation\(nsP)><p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst><p:sldIdLst>\(ids)</p:sldIdLst><p:sldSz cx=\"\(cx)\" cy=\"\(cy)\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>")
        z.add("ppt/_rels/presentation.xml.rels", prels)
        z.add("ppt/slideMasters/slideMaster1.xml", xml + "<p:sldMaster\(nsP)><p:cSld><p:bg><p:bgRef idx=\"1001\"><a:schemeClr val=\"bg1\"/></p:bgRef></p:bg><p:spTree>\(emptyTree)</p:spTree></p:cSld><p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/><p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst></p:sldMaster>")
        z.add("ppt/slideMasters/_rels/slideMaster1.xml.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"../theme/theme1.xml\"/></Relationships>")
        z.add("ppt/slideLayouts/slideLayout1.xml", xml + "<p:sldLayout\(nsP) type=\"blank\" preserve=\"1\"><p:cSld name=\"Kosong\"><p:spTree>\(emptyTree)</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>")
        z.add("ppt/slideLayouts/_rels/slideLayout1.xml.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"../slideMasters/slideMaster1.xml\"/></Relationships>")
        z.add("ppt/theme/theme1.xml", theme)
        for i in 0..<n {
            let sz = sizes[i]
            let s = min(Double(cx) / Double(sz.width), Double(cy) / Double(sz.height))
            let w = Int64(Double(sz.width) * s), h = Int64(Double(sz.height) * s)
            let x = (cx - w) / 2, y = (cy - h) / 2
            z.add("ppt/slides/slide\(i + 1).xml", xml + "<p:sld\(nsP)><p:cSld><p:spTree>\(emptyTree)<p:pic><p:nvPicPr><p:cNvPr id=\"2\" name=\"Halaman \(i + 1)\"/><p:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></p:cNvPicPr><p:nvPr/></p:nvPicPr><p:blipFill><a:blip r:embed=\"rId2\"/><a:stretch><a:fillRect/></a:stretch></p:blipFill><p:spPr><a:xfrm><a:off x=\"\(x)\" y=\"\(y)\"/><a:ext cx=\"\(w)\" cy=\"\(h)\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr></p:pic></p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>")
            z.add("ppt/slides/_rels/slide\(i + 1).xml.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../media/image\(i + 1).jpeg\"/></Relationships>")
            z.add("ppt/media/image\(i + 1).jpeg", jpegs[i])
        }
        return z.finish()
    }

    private static func sys(_ name: String, _ hex: String) -> String { "<a:\(name)><a:srgbClr val=\"\(hex)\"/></a:\(name)>" }
    private static let solid = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>"
    private static let ln = "<a:ln w=\"9525\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:ln>"
    private static let eff = "<a:effectStyle><a:effectLst/></a:effectStyle>"
    private static var theme: String {
        xml + "<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" name=\"CamScanMe\"><a:themeElements><a:clrScheme name=\"CamScanMe\"><a:dk1><a:sysClr val=\"windowText\" lastClr=\"000000\"/></a:dk1><a:lt1><a:sysClr val=\"window\" lastClr=\"FFFFFF\"/></a:lt1>"
            + sys("dk2", "1F2A30") + sys("lt2", "EEECE1") + sys("accent1", "1FB89A") + sys("accent2", "C0504D")
            + sys("accent3", "9BBB59") + sys("accent4", "8064A2") + sys("accent5", "4BACC6") + sys("accent6", "F79646")
            + sys("hlink", "0000FF") + sys("folHlink", "800080")
            + "</a:clrScheme><a:fontScheme name=\"CamScanMe\"><a:majorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont><a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme><a:fmtScheme name=\"CamScanMe\"><a:fillStyleLst>\(solid)\(solid)\(solid)</a:fillStyleLst><a:lnStyleLst>\(ln)\(ln)\(ln)</a:lnStyleLst><a:effectStyleLst>\(eff)\(eff)\(eff)</a:effectStyleLst><a:bgFillStyleLst>\(solid)\(solid)\(solid)</a:bgFillStyleLst></a:fmtScheme></a:themeElements><a:objectDefaults/><a:extraClrSchemeLst/></a:theme>"
    }
}
