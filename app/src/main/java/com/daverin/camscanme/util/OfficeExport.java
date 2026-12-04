package com.daverin.camscanme.util;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Membuat file Word (.docx), Excel (.xlsx) dan PowerPoint (.pptx) tanpa pustaka tambahan. */
public final class OfficeExport {

    private OfficeExport() {}

    private static String esc(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                default:
                    if (c >= 0x20 || c == '\t') b.append(c);
            }
        }
        return b.toString();
    }

    private static void put(ZipOutputStream z, String name, String content) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(content.getBytes(StandardCharsets.UTF_8));
        z.closeEntry();
    }

    private static void put(ZipOutputStream z, String name, byte[] content) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(content);
        z.closeEntry();
    }

    private static final String XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";

    // ===================== WORD =====================

    /** Setiap elemen = teks satu halaman; antarhalaman diberi page break. */
    public static void docx(OutputStream os, List<String> pages, String title) throws IOException {
        ZipOutputStream z = new ZipOutputStream(os);
        put(z, "[Content_Types].xml", XML
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>"
            + "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>"
            + "</Types>");
        put(z, "_rels/.rels", XML
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>"
            + "</Relationships>");
        put(z, "word/_rels/document.xml.rels", XML
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
            + "</Relationships>");
        put(z, "word/styles.xml", XML
            + "<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
            + "<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:cs=\"Calibri\"/>"
            + "<w:sz w:val=\"22\"/><w:szCs w:val=\"22\"/><w:lang w:val=\"id-ID\"/></w:rPr></w:rPrDefault>"
            + "<w:pPrDefault><w:pPr><w:spacing w:after=\"120\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>"
            + "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>"
            + "<w:style w:type=\"paragraph\" w:styleId=\"Title\"><w:name w:val=\"Title\"/><w:basedOn w:val=\"Normal\"/>"
            + "<w:rPr><w:b/><w:sz w:val=\"32\"/></w:rPr></w:style>"
            + "</w:styles>");

        StringBuilder body = new StringBuilder();
        if (title != null && !title.isEmpty()) {
            body.append("<w:p><w:pPr><w:pStyle w:val=\"Title\"/></w:pPr><w:r><w:t xml:space=\"preserve\">")
                .append(esc(title)).append("</w:t></w:r></w:p>");
        }
        for (int i = 0; i < pages.size(); i++) {
            String[] lines = pages.get(i).split("\n", -1);
            for (String line : lines) {
                body.append("<w:p><w:r><w:t xml:space=\"preserve\">").append(esc(line)).append("</w:t></w:r></w:p>");
            }
            if (i < pages.size() - 1) body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>");
        }
        put(z, "word/document.xml", XML
            + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\""
            + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><w:body>"
            + body
            + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>"
            + "<w:pgMar w:top=\"1134\" w:right=\"1134\" w:bottom=\"1134\" w:left=\"1134\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr>"
            + "</w:body></w:document>");
        z.finish();
        z.flush();
    }

    // ===================== EXCEL =====================

    private static String colName(int c) {
        StringBuilder s = new StringBuilder();
        c++;
        while (c > 0) {
            int m = (c - 1) % 26;
            s.insert(0, (char) ('A' + m));
            c = (c - 1) / 26;
        }
        return s.toString();
    }

    private static boolean isNumber(String s) {
        return s.matches("-?\\d{1,15}(\\.\\d+)?");
    }

    /** Satu sheet per elemen; setiap sheet = daftar baris, setiap baris = daftar sel. */
    public static void xlsx(OutputStream os, List<String> sheetNames, List<List<List<String>>> sheets) throws IOException {
        ZipOutputStream z = new ZipOutputStream(os);
        StringBuilder ct = new StringBuilder(XML
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
            + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 0; i < sheets.size(); i++) {
            ct.append("<Override PartName=\"/xl/worksheets/sheet").append(i + 1)
              .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        ct.append("</Types>");
        put(z, "[Content_Types].xml", ct.toString());
        put(z, "_rels/.rels", XML
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
            + "</Relationships>");

        StringBuilder wb = new StringBuilder(XML
            + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""
            + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>");
        StringBuilder rels = new StringBuilder(XML
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 0; i < sheets.size(); i++) {
            String name = esc(sheetNames.get(i).replaceAll("[\\\\/?*\\[\\]:]", " "));
            if (name.length() > 31) name = name.substring(0, 31);
            wb.append("<sheet name=\"").append(name).append("\" sheetId=\"").append(i + 1)
              .append("\" r:id=\"rId").append(i + 1).append("\"/>");
            rels.append("<Relationship Id=\"rId").append(i + 1)
                .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet")
                .append(i + 1).append(".xml\"/>");
        }
        wb.append("</sheets></workbook>");
        rels.append("<Relationship Id=\"rId").append(sheets.size() + 1)
            .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>");
        rels.append("</Relationships>");
        put(z, "xl/workbook.xml", wb.toString());
        put(z, "xl/_rels/workbook.xml.rels", rels.toString());
        put(z, "xl/styles.xml", XML
            + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
            + "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
            + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill></fills>"
            + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
            + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
            + "<cellXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/></cellXfs>"
            + "</styleSheet>");

        for (int i = 0; i < sheets.size(); i++) {
            List<List<String>> rows = sheets.get(i);
            int maxCols = 1;
            for (List<String> r : rows) maxCols = Math.max(maxCols, r.size());
            StringBuilder sh = new StringBuilder(XML
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><cols>");
            sh.append("<col min=\"1\" max=\"").append(maxCols).append("\" width=\"22\" customWidth=\"1\"/></cols><sheetData>");
            for (int r = 0; r < rows.size(); r++) {
                sh.append("<row r=\"").append(r + 1).append("\">");
                List<String> cells = rows.get(r);
                for (int c = 0; c < cells.size(); c++) {
                    String v = cells.get(c) == null ? "" : cells.get(c).trim();
                    if (v.isEmpty()) continue;
                    String ref = colName(c) + (r + 1);
                    if (isNumber(v)) {
                        sh.append("<c r=\"").append(ref).append("\"><v>").append(v).append("</v></c>");
                    } else {
                        sh.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                          .append(esc(v)).append("</t></is></c>");
                    }
                }
                sh.append("</row>");
            }
            sh.append("</sheetData></worksheet>");
            put(z, "xl/worksheets/sheet" + (i + 1) + ".xml", sh.toString());
        }
        z.finish();
        z.flush();
    }

    // ===================== POWERPOINT =====================

    private static final String NS_P = " xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
        + " xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\""
        + " xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\"";
    private static final String EMPTY_TREE = "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>"
        + "<p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>";

    /** Setiap halaman (JPEG) menjadi satu slide; ukuran slide mengikuti rasio halaman pertama. */
    public static void pptx(OutputStream os, List<byte[]> jpegs, List<int[]> sizes) throws IOException {
        int n = jpegs.size();
        // ukuran slide: lebar 10 inci (9144000 EMU)
        long cx = 9144000L;
        int[] s0 = sizes.isEmpty() ? new int[]{4, 3} : sizes.get(0);
        long cy = cx * Math.max(1, s0[1]) / Math.max(1, s0[0]);
        cy = Math.max(cx * 4 / 10, Math.min(cx * 16 / 10, cy));

        ZipOutputStream z = new ZipOutputStream(os);
        StringBuilder ct = new StringBuilder(XML
            + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
            + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
            + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
            + "<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>"
            + "<Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>"
            + "<Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/>"
            + "<Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/>"
            + "<Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>");
        for (int i = 1; i <= n; i++) {
            ct.append("<Override PartName=\"/ppt/slides/slide").append(i)
              .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>");
        }
        ct.append("</Types>");
        put(z, "[Content_Types].xml", ct.toString());
        put(z, "_rels/.rels", XML
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"ppt/presentation.xml\"/>"
            + "</Relationships>");

        StringBuilder sldIds = new StringBuilder();
        StringBuilder presRels = new StringBuilder(XML
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/>"
            + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"theme/theme1.xml\"/>");
        for (int i = 1; i <= n; i++) {
            sldIds.append("<p:sldId id=\"").append(255 + i).append("\" r:id=\"rId").append(i + 2).append("\"/>");
            presRels.append("<Relationship Id=\"rId").append(i + 2)
                .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide")
                .append(i).append(".xml\"/>");
        }
        presRels.append("</Relationships>");
        put(z, "ppt/presentation.xml", XML + "<p:presentation" + NS_P + ">"
            + "<p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst>"
            + "<p:sldIdLst>" + sldIds + "</p:sldIdLst>"
            + "<p:sldSz cx=\"" + cx + "\" cy=\"" + cy + "\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/>"
            + "</p:presentation>");
        put(z, "ppt/_rels/presentation.xml.rels", presRels.toString());

        put(z, "ppt/slideMasters/slideMaster1.xml", XML + "<p:sldMaster" + NS_P + ">"
            + "<p:cSld><p:bg><p:bgRef idx=\"1001\"><a:schemeClr val=\"bg1\"/></p:bgRef></p:bg><p:spTree>" + EMPTY_TREE + "</p:spTree></p:cSld>"
            + "<p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\""
            + " accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/>"
            + "<p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst>"
            + "</p:sldMaster>");
        put(z, "ppt/slideMasters/_rels/slideMaster1.xml.rels", XML
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/>"
            + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"../theme/theme1.xml\"/>"
            + "</Relationships>");
        put(z, "ppt/slideLayouts/slideLayout1.xml", XML + "<p:sldLayout" + NS_P + " type=\"blank\" preserve=\"1\">"
            + "<p:cSld name=\"Kosong\"><p:spTree>" + EMPTY_TREE + "</p:spTree></p:cSld>"
            + "<p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>");
        put(z, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", XML
            + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
            + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"../slideMasters/slideMaster1.xml\"/>"
            + "</Relationships>");
        put(z, "ppt/theme/theme1.xml", THEME);

        for (int i = 1; i <= n; i++) {
            int[] sz = sizes.get(i - 1);
            double s = Math.min((double) cx / sz[0], (double) cy / sz[1]);
            long w = (long) (sz[0] * s), h = (long) (sz[1] * s);
            long x = (cx - w) / 2, y = (cy - h) / 2;
            put(z, "ppt/slides/slide" + i + ".xml", XML + "<p:sld" + NS_P + "><p:cSld><p:spTree>" + EMPTY_TREE
                + "<p:pic><p:nvPicPr><p:cNvPr id=\"2\" name=\"Halaman " + i + "\"/><p:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></p:cNvPicPr><p:nvPr/></p:nvPicPr>"
                + "<p:blipFill><a:blip r:embed=\"rId2\"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>"
                + "<p:spPr><a:xfrm><a:off x=\"" + x + "\" y=\"" + y + "\"/><a:ext cx=\"" + w + "\" cy=\"" + h + "\"/></a:xfrm>"
                + "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr></p:pic>"
                + "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>");
            put(z, "ppt/slides/_rels/slide" + i + ".xml.rels", XML
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../media/image" + i + ".jpeg\"/>"
                + "</Relationships>");
            put(z, "ppt/media/image" + i + ".jpeg", jpegs.get(i - 1));
        }
        z.finish();
        z.flush();
    }

    private static String sys(String name, String hex) {
        return "<a:" + name + "><a:srgbClr val=\"" + hex + "\"/></a:" + name + ">";
    }

    private static final String SOLID = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>";
    private static final String LN = "<a:ln w=\"9525\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:ln>";
    private static final String EFF = "<a:effectStyle><a:effectLst/></a:effectStyle>";

    private static final String THEME = XML
        + "<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" name=\"CamScanMe\"><a:themeElements>"
        + "<a:clrScheme name=\"CamScanMe\">"
        + "<a:dk1><a:sysClr val=\"windowText\" lastClr=\"000000\"/></a:dk1><a:lt1><a:sysClr val=\"window\" lastClr=\"FFFFFF\"/></a:lt1>"
        + sys("dk2", "1F2A30") + sys("lt2", "EEECE1") + sys("accent1", "1FB89A") + sys("accent2", "C0504D")
        + sys("accent3", "9BBB59") + sys("accent4", "8064A2") + sys("accent5", "4BACC6") + sys("accent6", "F79646")
        + sys("hlink", "0000FF") + sys("folHlink", "800080")
        + "</a:clrScheme>"
        + "<a:fontScheme name=\"CamScanMe\"><a:majorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont>"
        + "<a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme>"
        + "<a:fmtScheme name=\"CamScanMe\">"
        + "<a:fillStyleLst>" + SOLID + SOLID + SOLID + "</a:fillStyleLst>"
        + "<a:lnStyleLst>" + LN + LN + LN + "</a:lnStyleLst>"
        + "<a:effectStyleLst>" + EFF + EFF + EFF + "</a:effectStyleLst>"
        + "<a:bgFillStyleLst>" + SOLID + SOLID + SOLID + "</a:bgFillStyleLst>"
        + "</a:fmtScheme></a:themeElements><a:objectDefaults/><a:extraClrSchemeLst/></a:theme>";
}
