package com.nguyen.docxview;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

/**
 * Chuyen file .docx thanh HTML gon nhe. Chi dung thu vien co san cua Java/Android.
 * Moi chu trong file deu duoc escape, chi sinh ra cac the HTML da biet truoc.
 */
public final class DocxConverter {

    public static final String IMAGE_BASE = "https://docx.local/img/";

    private static final int MAX_XML = 15 * 1024 * 1024;
    private static final int MAX_MEDIA = 24 * 1024 * 1024;
    private static final int MAX_HTML = 6 * 1024 * 1024;
    private static final int MAX_DEPTH = 60;

    public static final class Result {
        public final String html;
        public final Map<String, byte[]> images;

        Result(String html, Map<String, byte[]> images) {
            this.html = html;
            this.images = images;
        }
    }

    public static final class BadDocxException extends Exception {
        BadDocxException(String message) {
            super(message);
        }
    }

    public static final class TooBigException extends Exception {
        TooBigException() {
            super("file qua lon");
        }
    }

    private final Map<String, byte[]> media = new HashMap<String, byte[]>();
    private final Map<String, String> rels = new HashMap<String, String>();
    private final Map<String, Integer> headings = new HashMap<String, Integer>();
    private final Map<String, Element> styleLists = new HashMap<String, Element>();
    private final Map<String, Map<Integer, String>> numbering = new HashMap<String, Map<Integer, String>>();
    private final Map<String, Integer> counters = new HashMap<String, Integer>();
    private final Map<String, byte[]> used = new HashMap<String, byte[]>();
    private int depth;

    private DocxConverter() {
    }

    public static Result convert(InputStream in) throws IOException, BadDocxException, TooBigException {
        DocxConverter c = new DocxConverter();
        Map<String, byte[]> parts = c.unzip(in);
        byte[] main = parts.get("word/document.xml");
        if (main == null) {
            throw new BadDocxException("khong co word/document.xml");
        }
        c.readRels(parts.get("word/_rels/document.xml.rels"));
        c.readStyles(parts.get("word/styles.xml"));
        c.readNumbering(parts.get("word/numbering.xml"));
        Element body = child(c.parse(main).getDocumentElement(), "body");
        if (body == null) {
            throw new BadDocxException("khong co noi dung");
        }
        StringBuilder out = new StringBuilder();
        c.blocks(body, out);
        return new Result(out.toString(), c.used);
    }

    // ---------- doc zip va xml ----------

    private Map<String, byte[]> unzip(InputStream in) throws IOException, TooBigException {
        Map<String, byte[]> parts = new HashMap<String, byte[]>();
        ZipInputStream zip = new ZipInputStream(in);
        int mediaTotal = 0;
        ZipEntry entry;
        while ((entry = zip.getNextEntry()) != null) {
            String name = entry.getName();
            if (name.equals("word/document.xml") || name.equals("word/styles.xml")
                    || name.equals("word/numbering.xml") || name.equals("word/_rels/document.xml.rels")) {
                parts.put(name, readAll(zip, MAX_XML));
            } else if (name.startsWith("word/media/") && imageType(name) != null && mediaTotal < MAX_MEDIA) {
                try {
                    byte[] data = readAll(zip, MAX_MEDIA - mediaTotal);
                    mediaTotal += data.length;
                    media.put(name.substring("word/".length()), data);
                } catch (TooBigException skipImage) {
                    mediaTotal = MAX_MEDIA;
                }
            }
        }
        return parts;
    }

    static byte[] readAll(InputStream in, int limit) throws IOException, TooBigException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (out.size() + n > limit) {
                throw new TooBigException();
            }
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private Document parse(byte[] xml) throws IOException, BadDocxException {
        // docx that khong bao gio co DOCTYPE; chan luon de tranh XML entity
        String head = new String(xml, 0, Math.min(xml.length, 2048), "ISO-8859-1");
        if (head.contains("<!DOCTYPE") || (xml.length > 1 && (xml[0] == 0 || xml[1] == 0))) {
            throw new BadDocxException("xml khong hop le");
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
            return builder.parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException e) {
            throw new BadDocxException("khong tao duoc bo doc xml");
        } catch (SAXException e) {
            throw new BadDocxException("xml hong");
        }
    }

    private void readRels(byte[] xml) throws IOException, BadDocxException {
        if (xml == null) return;
        for (Element r : children(parse(xml).getDocumentElement(), "Relationship")) {
            String target = r.getAttribute("Target");
            if (target.startsWith("/word/")) target = target.substring("/word/".length());
            rels.put(r.getAttribute("Id"), target);
        }
    }

    private void readStyles(byte[] xml) throws IOException, BadDocxException {
        if (xml == null) return;
        for (Element style : children(parse(xml).getDocumentElement(), "style")) {
            String name = val(child(style, "name")).toLowerCase(Locale.ROOT);
            int level = 0;
            if (name.equals("title")) {
                level = 1;
            } else if (name.startsWith("heading ")) {
                level = number(name.substring(8), 0);
            } else {
                Element outline = child(child(style, "pPr"), "outlineLvl");
                if (outline != null) level = number(val(outline), 9) + 1;
            }
            if (level >= 1 && level <= 6) headings.put(attr(style, "styleId"), level);
            // nhieu kieu "List ..." khai bao danh sach ngay trong style
            Element numPr = child(child(style, "pPr"), "numPr");
            if (numPr != null) styleLists.put(attr(style, "styleId"), numPr);
        }
    }

    private void readNumbering(byte[] xml) throws IOException, BadDocxException {
        if (xml == null) return;
        Element root = parse(xml).getDocumentElement();
        Map<String, Map<Integer, String>> abstracts = new HashMap<String, Map<Integer, String>>();
        for (Element a : children(root, "abstractNum")) {
            Map<Integer, String> levels = new HashMap<Integer, String>();
            for (Element lvl : children(a, "lvl")) {
                levels.put(number(attr(lvl, "ilvl"), 0), val(child(lvl, "numFmt")));
            }
            abstracts.put(attr(a, "abstractNumId"), levels);
        }
        for (Element num : children(root, "num")) {
            Map<Integer, String> levels = abstracts.get(val(child(num, "abstractNumId")));
            if (levels != null) numbering.put(attr(num, "numId"), levels);
        }
    }

    // ---------- khoi: doan van, danh sach, bang ----------

    private static final class ListItem {
        int level;
        String numId;
        String format;
    }

    private void blocks(Element parent, StringBuilder out) throws TooBigException {
        if (++depth > MAX_DEPTH) {
            depth--;
            return;
        }
        List<String> open = new ArrayList<String>(); // cac the ul/ol dang mo
        for (Element e : children(parent, null)) {
            if (out.length() > MAX_HTML) throw new TooBigException();
            String tag = e.getLocalName();
            if ("p".equals(tag)) {
                ListItem item = listItem(e);
                if (item == null) {
                    closeLists(open, 0, out);
                    paragraph(e, out);
                } else {
                    listParagraph(e, item, open, out);
                }
                continue;
            }
            closeLists(open, 0, out);
            if ("tbl".equals(tag)) {
                table(e, out);
            } else if ("sdt".equals(tag)) {
                Element content = child(e, "sdtContent");
                if (content != null) blocks(content, out);
            } else if ("customXml".equals(tag) || "ins".equals(tag)) {
                blocks(e, out);
            }
        }
        closeLists(open, 0, out);
        depth--;
    }

    private ListItem listItem(Element p) {
        Element pPr = child(p, "pPr");
        Element numPr = child(pPr, "numPr");
        Element styled = styleLists.get(val(child(pPr, "pStyle")));
        if (numPr == null) numPr = styled;
        if (numPr == null) return null;
        String numId = val(child(numPr, "numId"));
        if (numId.length() == 0 && styled != null) numId = val(child(styled, "numId"));
        Map<Integer, String> levels = numbering.get(numId);
        if (levels == null) return null;
        ListItem item = new ListItem();
        item.numId = numId;
        String ilvl = val(child(numPr, "ilvl"));
        item.level = Math.max(0, Math.min(8, number(ilvl, 0)));
        String format = levels.get(item.level);
        item.format = format == null ? "bullet" : format;
        return item;
    }

    private void listParagraph(Element p, ListItem item, List<String> open, StringBuilder out)
            throws TooBigException {
        String tag = "bullet".equals(item.format) || "none".equals(item.format) ? "ul" : "ol";
        closeLists(open, item.level + 1, out);
        if (open.size() == item.level + 1) {
            if (open.get(item.level).equals(tag)) {
                out.append("</li>");
            } else {
                closeLists(open, item.level, out);
            }
        }
        while (open.size() <= item.level) {
            boolean last = open.size() == item.level;
            out.append('<').append(tag);
            if (last && tag.equals("ol")) {
                String type = listType(item.format);
                if (type != null) out.append(" type=\"").append(type).append('"');
                Integer done = counters.get(item.numId + ":" + item.level);
                if (done != null) out.append(" start=\"").append(done + 1).append('"');
            }
            out.append('>');
            open.add(tag);
            if (!last) out.append("<li class=\"skip\">");
        }
        String key = item.numId + ":" + item.level;
        Integer done = counters.get(key);
        counters.put(key, done == null ? 1 : done + 1);
        for (int deeper = item.level + 1; deeper <= 8; deeper++) {
            counters.remove(item.numId + ":" + deeper);
        }
        out.append("<li>");
        inline(p, out);
    }

    private static String listType(String format) {
        if ("lowerLetter".equals(format)) return "a";
        if ("upperLetter".equals(format)) return "A";
        if ("lowerRoman".equals(format)) return "i";
        if ("upperRoman".equals(format)) return "I";
        return null;
    }

    private static void closeLists(List<String> open, int keep, StringBuilder out) {
        while (open.size() > keep) {
            out.append("</li></").append(open.remove(open.size() - 1)).append('>');
        }
    }

    private void paragraph(Element p, StringBuilder out) throws TooBigException {
        Element pPr = child(p, "pPr");
        Integer level = headings.get(val(child(pPr, "pStyle")));
        String tag = level == null ? "p" : "h" + level;
        String align = val(child(pPr, "jc"));
        out.append('<').append(tag);
        if (align.equals("center")) out.append(" style=\"text-align:center\"");
        else if (align.equals("right") || align.equals("end")) out.append(" style=\"text-align:right\"");
        else if (align.equals("both")) out.append(" style=\"text-align:justify\"");
        out.append('>');
        int before = out.length();
        inline(p, out);
        if (out.length() == before) out.append("<br>");
        out.append("</").append(tag).append('>');
    }

    private void table(Element tbl, StringBuilder out) throws TooBigException {
        List<List<Element>> rows = new ArrayList<List<Element>>();
        for (Element tr : children(tbl, "tr")) rows.add(children(tr, "tc"));
        out.append("<div class=\"tbl\"><table>");
        for (int r = 0; r < rows.size(); r++) {
            out.append("<tr>");
            int column = 0;
            for (Element cell : rows.get(r)) {
                if (out.length() > MAX_HTML) throw new TooBigException();
                Element tcPr = child(cell, "tcPr");
                int span = Math.max(1, Math.min(64, number(val(child(tcPr, "gridSpan")), 1)));
                Element merge = child(tcPr, "vMerge");
                if (merge == null || val(merge).equals("restart")) {
                    out.append("<td");
                    if (span > 1) out.append(" colspan=\"").append(span).append('"');
                    if (merge != null) {
                        int height = 1;
                        while (r + height < rows.size() && continues(rows.get(r + height), column)) height++;
                        if (height > 1) out.append(" rowspan=\"").append(height).append('"');
                    }
                    out.append('>');
                    blocks(cell, out);
                    out.append("</td>");
                }
                column += span;
            }
            out.append("</tr>");
        }
        out.append("</table></div>");
    }

    private static boolean continues(List<Element> row, int column) {
        int at = 0;
        for (Element cell : row) {
            Element tcPr = child(cell, "tcPr");
            if (at == column) {
                Element merge = child(tcPr, "vMerge");
                return merge != null && !val(merge).equals("restart");
            }
            at += Math.max(1, number(val(child(tcPr, "gridSpan")), 1));
        }
        return false;
    }

    // ---------- trong dong: chu, anh ----------

    private void inline(Element parent, StringBuilder out) throws TooBigException {
        if (++depth > MAX_DEPTH) {
            depth--;
            return;
        }
        for (Element e : children(parent, null)) {
            String tag = e.getLocalName();
            if ("r".equals(tag)) {
                run(e, out);
            } else if ("hyperlink".equals(tag)) {
                out.append("<span class=\"a\">");
                inline(e, out);
                out.append("</span>");
            } else if ("ins".equals(tag) || "smartTag".equals(tag) || "fldSimple".equals(tag)
                    || "sdtContent".equals(tag)) {
                inline(e, out);
            } else if ("sdt".equals(tag)) {
                Element content = child(e, "sdtContent");
                if (content != null) inline(content, out);
            }
        }
        depth--;
    }

    private void run(Element r, StringBuilder out) throws TooBigException {
        Element rPr = child(r, "rPr");
        List<String> close = new ArrayList<String>();
        StringBuilder start = new StringBuilder();
        if (on(child(rPr, "b"))) wrap(start, close, "b");
        if (on(child(rPr, "i"))) wrap(start, close, "i");
        Element u = child(rPr, "u");
        if (u != null && !val(u).equals("none")) wrap(start, close, "u");
        if (on(child(rPr, "strike"))) wrap(start, close, "s");
        String vertical = val(child(rPr, "vertAlign"));
        if (vertical.equals("superscript")) wrap(start, close, "sup");
        if (vertical.equals("subscript")) wrap(start, close, "sub");
        String style = runStyle(rPr);
        if (style.length() > 0) {
            start.append("<span style=\"").append(style).append("\">");
            close.add("span");
        }
        StringBuilder body = new StringBuilder();
        runContent(r, body);
        if (body.length() == 0) return;
        out.append(start).append(body);
        for (int i = close.size() - 1; i >= 0; i--) out.append("</").append(close.get(i)).append('>');
    }

    private static void wrap(StringBuilder start, List<String> close, String tag) {
        start.append('<').append(tag).append('>');
        close.add(tag);
    }

    private static String runStyle(Element rPr) {
        StringBuilder style = new StringBuilder();
        String color = val(child(rPr, "color")).toUpperCase(Locale.ROOT);
        // den/trang bo qua de chu theo giao dien sang/toi
        if (color.matches("[0-9A-F]{6}") && !color.equals("000000") && !color.equals("FFFFFF")) {
            style.append("color:#").append(color).append(';');
        }
        int halfPoints = number(val(child(rPr, "sz")), 0);
        if (halfPoints > 0 && halfPoints != 22 && halfPoints != 24) {
            double em = Math.max(0.75, Math.min(2.4, halfPoints / 22.0));
            style.append("font-size:").append(Math.round(em * 100) / 100.0).append("em;");
        }
        return style.toString();
    }

    private void runContent(Element parent, StringBuilder out) throws TooBigException {
        if (++depth > MAX_DEPTH) {
            depth--;
            return;
        }
        for (Element e : children(parent, null)) {
            String tag = e.getLocalName();
            if ("t".equals(tag)) {
                escape(e.getTextContent(), out);
            } else if ("tab".equals(tag)) {
                out.append("<span class=\"tab\"></span>");
            } else if ("br".equals(tag) || "cr".equals(tag)) {
                out.append(attr(e, "type").equals("page") ? "<span class=\"page\"></span>" : "<br>");
            } else if ("noBreakHyphen".equals(tag)) {
                out.append('-');
            } else if ("drawing".equals(tag) || "pict".equals(tag)) {
                pictures(e, out);
            } else if ("AlternateContent".equals(tag)) {
                Element choice = child(e, "Choice");
                if (choice != null) runContent(choice, out);
            }
        }
        depth--;
    }

    private void pictures(Element drawing, StringBuilder out) throws TooBigException {
        int width = 0;
        List<Element> all = new ArrayList<Element>();
        descendants(drawing, all, 0);
        for (Element e : all) {
            String tag = e.getLocalName();
            if ("extent".equals(tag) && width == 0) {
                width = (int) Math.min(4000, longNumber(attr(e, "cx")) / 9525);
            } else if ("blip".equals(tag)) {
                image(attr(e, "embed"), width, out);
            } else if ("imagedata".equals(tag)) {
                image(attr(e, "id"), width, out);
            } else if ("t".equals(tag)) {
                escape(e.getTextContent(), out); // chu trong khung van ban
            }
        }
    }

    private void image(String id, int width, StringBuilder out) {
        String target = rels.get(id);
        byte[] data = target == null ? null : media.get(target);
        if (data == null) return;
        String name = "i" + used.size() + extension(target);
        used.put(name, data);
        out.append("<img loading=\"lazy\" alt=\"\" src=\"").append(IMAGE_BASE).append(name).append('"');
        if (width > 0) out.append(" style=\"width:").append(Math.round(width / 16.0 * 100) / 100.0).append("em\"");
        out.append('>');
    }

    private static String extension(String name) {
        return name.substring(name.lastIndexOf('.')).toLowerCase(Locale.ROOT);
    }

    public static String imageType(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".bmp")) return "image/bmp";
        return null;
    }

    // ---------- tien ich ----------

    static void escape(String text, StringBuilder out) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '&') out.append("&amp;");
            else if (c == '<') out.append("&lt;");
            else if (c == '>') out.append("&gt;");
            else if (c == '"') out.append("&quot;");
            else if (c == '\'') out.append("&#39;");
            else if (c >= 0x20 || c == '\t' || c == '\n') out.append(c);
        }
    }

    private static boolean on(Element toggle) {
        if (toggle == null) return false;
        String v = val(toggle);
        return !v.equals("0") && !v.equals("false") && !v.equals("off") && !v.equals("none");
    }

    private static List<Element> children(Element parent, String name) {
        List<Element> list = new ArrayList<Element>();
        if (parent == null) return list;
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && (name == null || name.equals(n.getLocalName()))) {
                list.add((Element) n);
            }
        }
        return list;
    }

    private static Element child(Element parent, String name) {
        if (parent == null) return null;
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element && name.equals(n.getLocalName())) return (Element) n;
        }
        return null;
    }

    private static void descendants(Element parent, List<Element> out, int level) {
        if (level > 30) return;
        for (Element e : children(parent, null)) {
            if ("Fallback".equals(e.getLocalName())) continue;
            out.add(e);
            descendants(e, out, level + 1);
        }
    }

    /** Thuoc tinh theo ten cuc bo, bo qua tien to namespace (w:val, r:embed...). */
    private static String attr(Element e, String name) {
        if (e == null) return "";
        org.w3c.dom.NamedNodeMap attributes = e.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node a = attributes.item(i);
            String local = a.getLocalName() != null ? a.getLocalName() : a.getNodeName();
            if (name.equals(local)) return a.getNodeValue();
        }
        return "";
    }

    private static String val(Element e) {
        return attr(e, "val");
    }

    private static int number(String text, int fallback) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long longNumber(String text) {
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
