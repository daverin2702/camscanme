package com.daverin.camscanme.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Penulis PDF ringan: setiap halaman berisi satu gambar JPEG (DCTDecode, sehingga ukuran file kecil),
 * nomor halaman opsional, dan kunci kata sandi opsional (Standard Security Handler, RC4 128-bit, R3)
 * yang didukung semua pembaca PDF.
 */
public final class PdfWriter {

    public static final class Page {
        public final byte[] jpeg;
        public final int imgW, imgH;
        public final float pageW, pageH;           // ukuran halaman (point, 72 dpi)
        public final float x, y, w, h;             // posisi gambar (asal kiri-bawah)
        public final String footer;                // teks nomor halaman, boleh null

        public Page(byte[] jpeg, int imgW, int imgH, float pageW, float pageH,
                    float x, float y, float w, float h, String footer) {
            this.jpeg = jpeg; this.imgW = imgW; this.imgH = imgH;
            this.pageW = pageW; this.pageH = pageH;
            this.x = x; this.y = y; this.w = w; this.h = h; this.footer = footer;
        }
    }

    private static final byte[] PAD = {
        (byte) 0x28, (byte) 0xBF, (byte) 0x4E, (byte) 0x5E, (byte) 0x4E, (byte) 0x75, (byte) 0x8A, (byte) 0x41,
        (byte) 0x64, (byte) 0x00, (byte) 0x4E, (byte) 0x56, (byte) 0xFF, (byte) 0xFA, (byte) 0x01, (byte) 0x08,
        (byte) 0x2E, (byte) 0x2E, (byte) 0x00, (byte) 0xB6, (byte) 0xD0, (byte) 0x68, (byte) 0x3E, (byte) 0x80,
        (byte) 0x2F, (byte) 0x0C, (byte) 0xA9, (byte) 0xFE, (byte) 0x64, (byte) 0x53, (byte) 0x69, (byte) 0x7A
    };
    private static final int PERMS = -4; // semua izin diberikan setelah kata sandi benar

    private final OutputStream out;
    private long pos = 0;
    private final List<Long> offsets = new ArrayList<>();
    private byte[] fileKey = null;

    private PdfWriter(OutputStream out) { this.out = out; }

    public static void write(OutputStream out, List<Page> pages, String password) throws IOException {
        new PdfWriter(out).run(pages, password);
    }

    // ---------- util ----------
    private void raw(byte[] b) throws IOException { out.write(b); pos += b.length; }
    private void raw(String s) throws IOException { raw(s.getBytes(StandardCharsets.ISO_8859_1)); }
    private static String f(float v) { return String.format(Locale.US, "%.2f", v); }

    private void beginObj(int num) throws IOException {
        while (offsets.size() < num) offsets.add(0L);
        offsets.set(num - 1, pos);
        raw(num + " 0 obj\n");
    }

    private void stream(int num, String dict, byte[] data) throws IOException {
        byte[] d = encrypt(num, data);
        beginObj(num);
        raw("<<" + dict + " /Length " + d.length + ">>\nstream\n");
        raw(d);
        raw("\nendstream\nendobj\n");
    }

    private byte[] encrypt(int objNum, byte[] data) {
        if (fileKey == null) return data;
        byte[] k = new byte[fileKey.length + 5];
        System.arraycopy(fileKey, 0, k, 0, fileKey.length);
        k[fileKey.length] = (byte) objNum;
        k[fileKey.length + 1] = (byte) (objNum >> 8);
        k[fileKey.length + 2] = (byte) (objNum >> 16);
        k[fileKey.length + 3] = 0;
        k[fileKey.length + 4] = 0;
        byte[] h = md5(k);
        byte[] objKey = new byte[Math.min(fileKey.length + 5, 16)];
        System.arraycopy(h, 0, objKey, 0, objKey.length);
        return rc4(objKey, data);
    }

    // ---------- main ----------
    private void run(List<Page> pages, String password) throws IOException {
        byte[] id = new byte[16];
        new SecureRandom().nextBytes(id);
        String idHex = hex(id);

        int n = pages.size();
        int fontObj = 3;
        int first = 4;                       // per halaman: page, content, image
        int encObj = first + n * 3;

        String oHex = null, uHex = null;
        if (password != null && !password.isEmpty()) {
            byte[] pw = password.getBytes(StandardCharsets.ISO_8859_1);
            byte[] o = computeO(pw, pw);
            fileKey = computeKey(pw, o, id);
            byte[] u = computeU(fileKey, id);
            oHex = hex(o); uHex = hex(u);
        }

        raw("%PDF-1.4\n%âãÏÓ\n");

        beginObj(1);
        raw("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < n; i++) kids.append(first + i * 3).append(" 0 R ");
        beginObj(2);
        raw("<< /Type /Pages /Count " + n + " /Kids [" + kids + "] >>\nendobj\n");

        beginObj(fontObj);
        raw("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n");

        for (int i = 0; i < n; i++) {
            Page p = pages.get(i);
            int pageObj = first + i * 3, contentObj = pageObj + 1, imgObj = pageObj + 2;
            beginObj(pageObj);
            raw("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + f(p.pageW) + " " + f(p.pageH) + "]"
                + " /Resources << /XObject << /Im0 " + imgObj + " 0 R >> /Font << /F1 " + fontObj + " 0 R >> >>"
                + " /Contents " + contentObj + " 0 R >>\nendobj\n");

            StringBuilder c = new StringBuilder();
            c.append("q 1 1 1 rg 0 0 ").append(f(p.pageW)).append(' ').append(f(p.pageH)).append(" re f Q\n");
            c.append("q ").append(f(p.w)).append(" 0 0 ").append(f(p.h)).append(' ')
             .append(f(p.x)).append(' ').append(f(p.y)).append(" cm /Im0 Do Q\n");
            if (p.footer != null) {
                String t = p.footer.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
                float tw = t.length() * 9 * 0.5f;
                c.append("BT 0.3 0.3 0.3 rg /F1 9 Tf ").append(f(p.pageW / 2 - tw / 2)).append(" 8 Td (")
                 .append(t).append(") Tj ET\n");
            }
            stream(contentObj, "", c.toString().getBytes(StandardCharsets.ISO_8859_1));
            stream(imgObj, " /Type /XObject /Subtype /Image /Width " + p.imgW + " /Height " + p.imgH
                + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode", p.jpeg);
        }

        int size = n * 3 + 4;
        if (oHex != null) {
            beginObj(encObj);
            raw("<< /Filter /Standard /V 2 /R 3 /Length 128 /P " + PERMS
                + " /O <" + oHex + "> /U <" + uHex + "> >>\nendobj\n");
            size = encObj + 1;
        }

        long xref = pos;
        raw("xref\n0 " + size + "\n0000000000 65535 f \n");
        for (int i = 0; i < size - 1; i++) {
            raw(String.format(Locale.US, "%010d 00000 n \n", offsets.get(i)));
        }
        raw("trailer\n<< /Size " + size + " /Root 1 0 R /ID [<" + idHex + "> <" + idHex + ">]"
            + (oHex != null ? " /Encrypt " + encObj + " 0 R" : "") + " >>\nstartxref\n" + xref + "\n%%EOF\n");
        out.flush();
    }

    // ---------- Standard Security Handler R3 ----------
    private static byte[] pad(byte[] pw) {
        byte[] r = new byte[32];
        int n = Math.min(pw.length, 32);
        System.arraycopy(pw, 0, r, 0, n);
        System.arraycopy(PAD, 0, r, n, 32 - n);
        return r;
    }

    private static byte[] computeO(byte[] ownerPw, byte[] userPw) {
        byte[] h = md5(pad(ownerPw));
        for (int i = 0; i < 50; i++) h = md5(h);
        byte[] key = new byte[16];
        System.arraycopy(h, 0, key, 0, 16);
        byte[] r = rc4(key, pad(userPw));
        for (int i = 1; i <= 19; i++) r = rc4(xor(key, i), r);
        return r;
    }

    private static byte[] computeKey(byte[] userPw, byte[] o, byte[] id) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        b.write(pad(userPw), 0, 32);
        b.write(o, 0, o.length);
        b.write(PERMS & 0xff); b.write((PERMS >> 8) & 0xff); b.write((PERMS >> 16) & 0xff); b.write((PERMS >> 24) & 0xff);
        b.write(id, 0, id.length);
        byte[] h = md5(b.toByteArray());
        for (int i = 0; i < 50; i++) {
            byte[] t = new byte[16];
            System.arraycopy(h, 0, t, 0, 16);
            h = md5(t);
        }
        byte[] key = new byte[16];
        System.arraycopy(h, 0, key, 0, 16);
        return key;
    }

    private static byte[] computeU(byte[] key, byte[] id) {
        byte[] t = new byte[32 + id.length];
        System.arraycopy(PAD, 0, t, 0, 32);
        System.arraycopy(id, 0, t, 32, id.length);
        byte[] r = rc4(key, md5(t));
        for (int i = 1; i <= 19; i++) r = rc4(xor(key, i), r);
        byte[] u = new byte[32];
        System.arraycopy(r, 0, u, 0, 16);
        System.arraycopy(PAD, 0, u, 16, 16);
        return u;
    }

    private static byte[] xor(byte[] key, int v) {
        byte[] k = new byte[key.length];
        for (int i = 0; i < key.length; i++) k[i] = (byte) (key[i] ^ v);
        return k;
    }

    private static byte[] md5(byte[] in) {
        try {
            return MessageDigest.getInstance("MD5").digest(in);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static byte[] rc4(byte[] key, byte[] data) {
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + (key[i % key.length] & 0xff)) & 0xff;
            int t = s[i]; s[i] = s[j]; s[j] = t;
        }
        byte[] out = new byte[data.length];
        int a = 0, b = 0;
        for (int k = 0; k < data.length; k++) {
            a = (a + 1) & 0xff;
            b = (b + s[a]) & 0xff;
            int t = s[a]; s[a] = s[b]; s[b] = t;
            out[k] = (byte) (data[k] ^ s[(s[a] + s[b]) & 0xff]);
        }
        return out;
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }
}
