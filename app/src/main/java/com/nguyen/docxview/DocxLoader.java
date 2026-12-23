package com.nguyen.docxview;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tai file docx theo link http/https, co luu ban sao de mo lai khi mat mang. */
public final class DocxLoader {

    private static final int MAX_FILE = 25 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 8;

    public static final class LoadException extends Exception {
        /** NOT_FOUND, NOT_DOCX, OFFLINE hoac TOO_BIG */
        public final String code;

        LoadException(String code) {
            super(code);
            this.code = code;
        }
    }

    private final File cacheDir;

    public DocxLoader(File cacheDir) {
        this.cacheDir = cacheDir;
    }

    /** Doi link chia se (Google Drive/Docs, Dropbox, GitHub) thanh link tai truc tiep. */
    public static String directLink(String url) {
        Matcher m = Pattern.compile("^https?://docs\\.google\\.com/document/d/([\\w-]+).*").matcher(url);
        if (m.matches()) return "https://docs.google.com/document/d/" + m.group(1) + "/export?format=docx";
        m = Pattern.compile("^https?://drive\\.google\\.com/(?:file/d/|open\\?id=)([\\w-]+).*").matcher(url);
        if (m.matches()) return "https://drive.google.com/uc?export=download&id=" + m.group(1);
        if (url.matches("^https?://(www\\.)?dropbox\\.com/.*")) {
            if (url.contains("dl=0")) return url.replace("dl=0", "dl=1");
            return url + (url.contains("?") ? "&dl=1" : "?dl=1");
        }
        m = Pattern.compile("^https?://github\\.com/([^/]+/[^/]+)/blob/(.+)$").matcher(url);
        if (m.matches()) return "https://github.com/" + m.group(1) + "/raw/" + m.group(2);
        return url;
    }

    /**
     * Tra ve file docx trong bo nho dem. Luon thu tai moi truoc; neu mat mang
     * thi dung ban da luu (neu co).
     */
    public File fetch(String link, boolean online) throws LoadException {
        File target = cacheFile(link);
        try {
            byte[] data = download(directLink(link));
            if (data.length < 4 || data[0] != 'P' || data[1] != 'K') throw new LoadException("NOT_DOCX");
            File folder = target.getParentFile();
            if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("khong tao duoc thu muc");
            File part = new File(folder, target.getName() + "." + Thread.currentThread().getId() + ".part");
            try (FileOutputStream out = new FileOutputStream(part)) {
                out.write(data);
            }
            if (!part.renameTo(target)) throw new IOException("khong luu duoc");
            return target;
        } catch (DocxConverter.TooBigException e) {
            throw new LoadException("TOO_BIG");
        } catch (IOException e) {
            if (!online && target.isFile()) return target;
            throw new LoadException(online ? "NOT_FOUND" : "OFFLINE");
        }
    }

    private static byte[] download(String url)
            throws IOException, LoadException, DocxConverter.TooBigException {
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            URL address = new URL(url);
            String protocol = address.getProtocol();
            if (!protocol.equals("http") && !protocol.equals("https")) throw new LoadException("NOT_FOUND");
            HttpURLConnection connection = (HttpURLConnection) address.openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            // tu xu ly chuyen huong de di duoc ca tu http sang https
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "XemDocx/1.0");
            try {
                int status = connection.getResponseCode();
                if (status >= 300 && status < 400) {
                    String next = connection.getHeaderField("Location");
                    if (next == null) throw new LoadException("NOT_FOUND");
                    url = new URL(address, next).toString();
                    continue;
                }
                if (status != 200) throw new LoadException("NOT_FOUND");
                if (connection.getContentLength() > MAX_FILE) throw new LoadException("TOO_BIG");
                try (InputStream in = connection.getInputStream()) {
                    return DocxConverter.readAll(in, MAX_FILE);
                }
            } finally {
                connection.disconnect();
            }
        }
        throw new LoadException("NOT_FOUND");
    }

    public static DocxConverter.Result read(File file) throws LoadException {
        try (InputStream in = new FileInputStream(file)) {
            return DocxConverter.convert(in);
        } catch (DocxConverter.BadDocxException e) {
            file.delete();
            throw new LoadException("NOT_DOCX");
        } catch (DocxConverter.TooBigException e) {
            throw new LoadException("TOO_BIG");
        } catch (IOException e) {
            file.delete();
            throw new LoadException("NOT_DOCX");
        }
    }

    public void forget(String link) {
        cacheFile(link).delete();
    }

    public void forgetAll() {
        File[] files = new File(cacheDir, "docs").listFiles();
        if (files == null) return;
        for (File f : files) f.delete();
    }

    private File cacheFile(String link) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(link.getBytes("UTF-8"));
            StringBuilder name = new StringBuilder();
            for (byte b : hash) name.append(String.format("%02x", b & 0xff));
            return new File(new File(cacheDir, "docs"), name + ".docx");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
