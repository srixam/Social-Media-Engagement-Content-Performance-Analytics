package com.socialmedia.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Minimal, standards-compliant pure Java OOXML (.pptx) PowerPoint generator.
 * Supports 16:9 widescreen slides with header bars, bullet lists, and embedded PNG charts.
 */
public class PptxBuilder {
    private static final long EMU_PER_INCH = 914400L;
    private static final long SLIDE_W = 12192000L; // 13.333 in
    private static final long SLIDE_H = 6858000L;  // 7.5 in

    public record SlideSpec(String title, String subtitle, List<String> bullets, Path chartPng, boolean isTitleSlide) {}

    private final List<SlideSpec> slides = new ArrayList<>();

    public void addTitleSlide(String title, String subtitle) {
        slides.add(new SlideSpec(title, subtitle, List.of(), null, true));
    }

    public void addContentSlide(String title, List<String> bullets, Path chartPng) {
        slides.add(new SlideSpec(title, null, bullets, chartPng, false));
    }

    public void save(Path outPath) throws IOException {
        Files.createDirectories(outPath.getParent());
        List<Path> mediaImages = new ArrayList<>();
        int[] slideImageIdx = new int[slides.size()];
        for (int i = 0; i < slides.size(); i++) {
            Path png = slides.get(i).chartPng();
            if (png != null && Files.exists(png)) {
                mediaImages.add(png);
                slideImageIdx[i] = mediaImages.size();
            } else {
                slideImageIdx[i] = -1;
            }
        }

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(outPath))) {
            writeEntry(zos, "[Content_Types].xml", contentTypesXml(slides.size(), !mediaImages.isEmpty()));
            writeEntry(zos, "_rels/.rels", rootRelsXml());
            writeEntry(zos, "ppt/presentation.xml", presentationXml(slides.size()));
            writeEntry(zos, "ppt/_rels/presentation.xml.rels", presentationRelsXml(slides.size()));
            writeEntry(zos, "ppt/theme/theme1.xml", themeXml());
            writeEntry(zos, "ppt/slideMasters/slideMaster1.xml", slideMasterXml());
            writeEntry(zos, "ppt/slideMasters/_rels/slideMaster1.xml.rels", slideMasterRelsXml());
            writeEntry(zos, "ppt/slideLayouts/slideLayout1.xml", slideLayoutXml());
            writeEntry(zos, "ppt/slideLayouts/_rels/slideLayout1.xml.rels", slideLayoutRelsXml());

            for (int i = 0; i < mediaImages.size(); i++) {
                ZipEntry e = new ZipEntry("ppt/media/image" + (i + 1) + ".png");
                zos.putNextEntry(e);
                zos.write(Files.readAllBytes(mediaImages.get(i)));
                zos.closeEntry();
            }

            for (int i = 0; i < slides.size(); i++) {
                int sNum = i + 1;
                int imgIdx = slideImageIdx[i];
                writeEntry(zos, "ppt/slides/slide" + sNum + ".xml", slideXml(slides.get(i), imgIdx > 0));
                writeEntry(zos, "ppt/slides/_rels/slide" + sNum + ".xml.rels", slideRelsXml(imgIdx));
            }
        }
    }

    private static void writeEntry(ZipOutputStream zos, String name, String content) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;");
    }

    private static String contentTypesXml(int slideCount, boolean hasPng) {
        StringBuilder sb = new StringBuilder("""
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
            """);
        if (hasPng) {
            sb.append("  <Default Extension=\"png\" ContentType=\"image/png\"/>\n");
        }
        sb.append("""
              <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
              <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
              <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
              <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
            """);
        for (int i = 1; i <= slideCount; i++) {
            sb.append("  <Override PartName=\"/ppt/slides/slide").append(i)
                .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>\n");
        }
        sb.append("</Types>");
        return sb.toString();
    }

    private static String rootRelsXml() {
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
            </Relationships>
            """;
    }

    private static String presentationXml(int slideCount) {
        StringBuilder sb = new StringBuilder("""
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                            xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
              <p:sldMasterIdLst>
                <p:sldMasterId id="2147483648" r:id="rId1"/>
              </p:sldMasterIdLst>
              <p:sldIdLst>
            """);
        for (int i = 1; i <= slideCount; i++) {
            sb.append("    <p:sldId id=\"").append(255 + i).append("\" r:id=\"rId").append(i + 1).append("\"/>\n");
        }
        sb.append("  </p:sldIdLst>\n")
            .append("  <p:sldSz cx=\"").append(SLIDE_W).append("\" cy=\"").append(SLIDE_H).append("\"/>\n")
            .append("  <p:notesSz cx=\"6858000\" cy=\"9144000\"/>\n")
            .append("</p:presentation>");
        return sb.toString();
    }

    private static String presentationRelsXml(int slideCount) {
        StringBuilder sb = new StringBuilder("""
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>
            """);
        for (int i = 1; i <= slideCount; i++) {
            sb.append("  <Relationship Id=\"rId").append(i + 1)
                .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide")
                .append(i).append(".xml\"/>\n");
        }
        sb.append("  <Relationship Id=\"rId").append(slideCount + 2)
            .append("\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"theme/theme1.xml\"/>\n")
            .append("</Relationships>");
        return sb.toString();
    }

    private static String slideMasterXml() {
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                         xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                         xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
              <p:cSld>
                <p:spTree>
                  <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                  <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
                </p:spTree>
              </p:cSld>
              <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
              <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
            </p:sldMaster>
            """;
    }

    private static String slideMasterRelsXml() {
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
              <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
            </Relationships>
            """;
    }

    private static String slideLayoutXml() {
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                         xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                         xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
              <p:cSld name="Blank">
                <p:spTree>
                  <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                  <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
                </p:spTree>
              </p:cSld>
            </p:sldLayout>
            """;
    }

    private static String slideLayoutRelsXml() {
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
            </Relationships>
            """;
    }

    private static String themeXml() {
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="CapstoneTheme">
              <a:themeElements>
                <a:clrScheme name="Capstone">
                  <a:dk1><a:srgbClr val="282D37"/></a:dk1>
                  <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
                  <a:dk2><a:srgbClr val="192D4B"/></a:dk2>
                  <a:lt2><a:srgbClr val="F0F4F9"/></a:lt2>
                  <a:accent1><a:srgbClr val="2D69A5"/></a:accent1>
                  <a:accent2><a:srgbClr val="27AE60"/></a:accent2>
                  <a:accent3><a:srgbClr val="E67E22"/></a:accent3>
                  <a:accent4><a:srgbClr val="8E44AD"/></a:accent4>
                  <a:accent5><a:srgbClr val="E74C3C"/></a:accent5>
                  <a:accent6><a:srgbClr val="16A085"/></a:accent6>
                  <a:hlink><a:srgbClr val="2D69A5"/></a:hlink>
                  <a:folHlink><a:srgbClr val="69737D"/></a:folHlink>
                </a:clrScheme>
                <a:fontScheme name="Standard">
                  <a:majorFont><a:latin typeface="Calibri"/></a:majorFont>
                  <a:minorFont><a:latin typeface="Calibri"/></a:minorFont>
                </a:fontScheme>
                <a:fmtScheme name="Standard">
                  <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst>
                  <a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst>
                  <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
                  <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst>
                </a:fmtScheme>
              </a:themeElements>
            </a:theme>
            """;
    }

    private static String slideRelsXml(int mediaImageIndex) {
        StringBuilder sb = new StringBuilder("""
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
            """);
        if (mediaImageIndex > 0) {
            sb.append("  <Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../media/image")
                .append(mediaImageIndex).append(".png\"/>\n");
        }
        sb.append("</Relationships>");
        return sb.toString();
    }

    private static String slideXml(SlideSpec spec, boolean hasImage) {
        StringBuilder sb = new StringBuilder("""
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                   xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                   xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
              <p:cSld>
                <p:spTree>
                  <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
                  <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
            """);

        // Light background rectangle
        sb.append(rectShape(2, "Background", 0, 0, SLIDE_W, SLIDE_H, "F0F4F9"));

        if (spec.isTitleSlide()) {
            sb.append(rectShape(3, "Accent", 0, 0, 457200L, SLIDE_H, "192D4B"));
            sb.append(textBox(4, "Title", in(1.1), in(1.8), in(11.0), in(1.6),
                List.of(spec.title()), 3400, "192D4B", true));
            sb.append(textBox(5, "Subtitle", in(1.1), in(3.6), in(10.8), in(1.8),
                List.of(spec.subtitle().split("\n")), 2100, "2D69A5", false));
        } else {
            // Navy top bar
            sb.append(rectShape(3, "Header", 0, 0, SLIDE_W, in(1.0), "192D4B"));
            sb.append(textBox(4, "HeaderTitle", in(0.55), in(0.18), in(12.2), in(0.65),
                List.of(spec.title()), 2500, "FFFFFF", true));

            long bodyW = hasImage ? in(5.9) : in(11.8);
            int fontSz = hasImage ? 1650 : 1950;
            List<String> bulletLines = spec.bullets().stream().map(b -> "• " + b).toList();
            sb.append(textBox(5, "Bullets", in(0.55), in(1.3), bodyW, in(5.4),
                bulletLines, fontSz, "282D37", false));

            if (hasImage) {
                sb.append(imagePic(6, "Chart", in(6.65), in(1.35), in(6.15), in(4.1)));
            }

            sb.append(textBox(7, "Footer", in(0.55), in(7.05), in(11.8), in(0.3),
                List.of("Social Media Engagement & Content Performance Analytics (Java Pipeline)"),
                950, "69737D", false));
        }

        sb.append("    </p:spTree>\n  </p:cSld>\n</p:sld>");
        return sb.toString();
    }

    private static long in(double inches) {
        return Math.round(inches * EMU_PER_INCH);
    }

    private static String rectShape(int id, String name, long x, long y, long cx, long cy, String hexColor) {
        return """
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="%d" name="%s"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
                    <p:spPr>
                      <a:xfrm><a:off x="%d" y="%d"/><a:ext cx="%d" cy="%d"/></a:xfrm>
                      <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                      <a:solidFill><a:srgbClr val="%s"/></a:solidFill>
                      <a:ln><a:noFill/></a:ln>
                    </p:spPr>
                  </p:sp>
            """.formatted(id, esc(name), x, y, cx, cy, hexColor);
    }

    private static String textBox(
        int id, String name, long x, long y, long cx, long cy,
        List<String> paragraphs, int fontSizePt100, String hexColor, boolean bold
    ) {
        StringBuilder pXml = new StringBuilder();
        for (String line : paragraphs) {
            pXml.append("<a:p><a:pPr><a:spcAft><a:spcPts val=\"1000\"/></a:spcAft></a:pPr><a:r><a:rPr lang=\"en-US\" sz=\"")
                .append(fontSizePt100).append("\" b=\"").append(bold ? "1" : "0")
                .append("\"><a:solidFill><a:srgbClr val=\"").append(hexColor)
                .append("\"/></a:solidFill></a:rPr><a:t>").append(esc(line)).append("</a:t></a:r></a:p>");
        }
        return """
                  <p:sp>
                    <p:nvSpPr><p:cNvPr id="%d" name="%s"/><p:cNvSpPr txBox="1"/><p:nvPr/></p:nvSpPr>
                    <p:spPr>
                      <a:xfrm><a:off x="%d" y="%d"/><a:ext cx="%d" cy="%d"/></a:xfrm>
                      <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                      <a:noFill/>
                    </p:spPr>
                    <p:txBody>
                      <a:bodyPr wrap="square"/>
                      <a:lstStyle/>
                      %s
                    </p:txBody>
                  </p:sp>
            """.formatted(id, esc(name), x, y, cx, cy, pXml.toString());
    }

    private static String imagePic(int id, String name, long x, long y, long cx, long cy) {
        return """
                  <p:pic>
                    <p:nvPicPr><p:cNvPr id="%d" name="%s"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr>
                    <p:blipFill>
                      <a:blip r:embed="rId2"/>
                      <a:stretch><a:fillRect/></a:stretch>
                    </p:blipFill>
                    <p:spPr>
                      <a:xfrm><a:off x="%d" y="%d"/><a:ext cx="%d" cy="%d"/></a:xfrm>
                      <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
                    </p:spPr>
                  </p:pic>
            """.formatted(id, esc(name), x, y, cx, cy);
    }
}
