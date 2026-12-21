package org.donriro.nastavnik.mentorship.pdf;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.donriro.nastavnik.mentorship.entity.Mentorship;
import org.donriro.nastavnik.user.entity.User;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

@Component
public class MentorshipOrderPdfGenerator {

    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float LEFT = 48;
    private static final float RIGHT = 48;
    private static final float CONTENT_WIDTH = PAGE_WIDTH - LEFT - RIGHT;
    private static final float BOTTOM = 48;

    public byte[] generate(String organizationName, int startYear, int endYear,
                           String curatorPosition, String curatorName, List<Mentorship> pairs) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream();
             InputStream fontInput = new ClassPathResource("fonts/NotoSerif-Regular.ttf").getInputStream()) {

            PDType0Font font = PDType0Font.load(document, fontInput);
            Writer writer = new Writer(document, font);

            writer.centered("ОФИЦИАЛЬНЫЙ БЛАНК", 9, 28);
            writer.centered("ПРИКАЗ", 16, 54);
            writer.text("____________", LEFT, writer.getY() - 10, 10);
            writer.text("№ ____________", PAGE_WIDTH - RIGHT - 95, writer.getY() - 10, 10);
            writer.gap(25);

            writer.paragraph("О формировании наставнических пар в " + organizationName, 11, 0, 7);
            writer.paragraphWithFirstLineIndent("Во исполнение Положения о региональной системе (целевой модели) наставничества педагогических работников образовательных организаций Донецкой Народной Республики, утвержденной приказом ГБО ДПО «ДОНРИРО» от 21.10.2024 г. № 129, в соответствии с Дорожной картой реализации целевой модели наставничества в " + organizationName + " на " + startYear + "-" + endYear + " учебный год, утвержденной приказом от _______________.", 9.5f, 24, 8);

            writer.centeredLine("ПРИКАЗЫВАЮ:", 10);
            writer.paragraph("1. Сформировать следующие наставнические пары:", 10, 0, 5);

            writer.table(pairs);

            writer.paragraph("2. Наставническим парам разработать индивидуальные программы наставляемых (далее ИПН).", 9.5f, 0, 3);
            writer.gap(12);
            writer.text("Срок: до _______________", PAGE_WIDTH - RIGHT - 150, writer.getY() - 2, 9.5f);
            writer.gap(9);

            writer.paragraph("3. Куратору наставнических пар " + safe(curatorPosition) + " " + curatorName + ":", 9.5f, 0, 3);
            writer.paragraph("3.1. Оказывать содействие наставническим парам в разработке ИПН, их корректировке и отслеживании результатов.", 9.5f, 18, 2);
            writer.paragraph("3.2. Осуществлять мониторинг реализации ИПН.", 9.5f, 18, 2);
            writer.paragraph("3.3. Один раз в полугодие представлять директору отчет о реализации ИПН.", 9.5f, 18, 5);
            writer.paragraph("4. Контроль исполнения данного приказа оставляю за собой.", 9.5f, 0, 28);

            writer.text("Директор", LEFT, writer.getY(), 10);
            writer.text("__________________", PAGE_WIDTH - RIGHT - 125, writer.getY(), 10);
            writer.close();

            document.getDocumentInformation().setTitle("Приказ о формировании наставнических пар");
            document.getDocumentInformation().setAuthor("Наставник+");
            document.save(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось сформировать приказ о наставнических парах.", exception);
        }
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private static String participant(User user) {
        String fullName = String.join(" ", List.of(user.getLastName(), user.getFirstName(), user.getMiddleName() == null ? "" : user.getMiddleName())
                .stream().filter(value -> value != null && !value.isBlank()).toList());
        String position = safe(user.getPosition());
        return position.isBlank() ? fullName : fullName + ", " + position;
    }

    private static class Writer {
        private final PDDocument document;
        private final PDType0Font font;
        private PDPage page;
        private PDPageContentStream stream;
        private float y;

        private Writer(PDDocument document, PDType0Font font) throws IOException {
            this.document = document;
            this.font = font;
            newPage();
        }

        private void newPage() throws IOException {
            if (stream != null) stream.close();
            page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = PAGE_HEIGHT - 45;
        }

        private void close() throws IOException {
            if (stream != null) {
                stream.close();
                stream = null;
            }
        }

        private float getY() {
            return y;
        }

        private void gap(float amount) {
            y -= amount;
        }

        private void centered(String value, float size, float baseline) throws IOException {
            float width = font.getStringWidth(value) / 1000 * size;
            text(value, Math.max(LEFT, (PAGE_WIDTH - width) / 2), PAGE_HEIGHT - baseline, size);
            y = PAGE_HEIGHT - baseline - size - 5;
        }

        private void text(String value, float x, float top, float size) throws IOException {
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(x, top);
            stream.showText(value);
            stream.endText();
        }

        private void centeredLine(String value, float size) throws IOException {
            float width = font.getStringWidth(value) / 1000 * size;
            text(value, Math.max(LEFT, (PAGE_WIDTH - width) / 2), y - size, size);
            y -= size + 5;
        }

        private void paragraphWithFirstLineIndent(String value, float size, float firstLineIndent,
                                                   float after) throws IOException {
            List<String> lines = wrap(value, CONTENT_WIDTH, size);
            float lineHeight = size + 4;
            if (y - lines.size() * lineHeight < BOTTOM) newPage();

            boolean firstLine = true;
            for (String line : lines) {
                float indent = firstLine ? firstLineIndent : 0;
                text(line, LEFT + indent, y - size, size);
                y -= lineHeight;
                firstLine = false;
            }
            y -= after;
        }

        private List<String> wrap(String value, float maxWidth, float size) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : value.trim().split("\\s+")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                float width = font.getStringWidth(candidate) / 1000 * size;
                if (width > maxWidth && !line.isEmpty()) {
                    lines.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            if (!line.isEmpty()) lines.add(line.toString());
            return lines;
        }

        private void paragraph(String value, float size, float indent, float after) throws IOException {
            float width = CONTENT_WIDTH - indent;
            List<String> lines = wrap(value, width, size);
            float lineHeight = size + 4;
            if (y - lines.size() * lineHeight < BOTTOM) newPage();
            for (String line : lines) {
                text(line, LEFT + indent, y - size, size);
                y -= lineHeight;
            }
            y -= after;
        }

        private void table(List<Mentorship> pairs) throws IOException {
            float[] widths = {30, 230, CONTENT_WIDTH - 260};
            tableHeader(widths);
            int index = 1;
            for (Mentorship pair : pairs) {
                String mentor = participant(pair.getMentor());
                String mentee = participant(pair.getMentee());
                List<String> mentorLines = wrap(mentor, widths[1] - 10, 8.5f);
                List<String> menteeLines = wrap(mentee, widths[2] - 10, 8.5f);
                int maxLines = Math.max(mentorLines.size(), menteeLines.size());
                float rowHeight = Math.max(28, maxLines * 12 + 10);
                if (y - rowHeight < BOTTOM) {
                    newPage();
                    tableHeader(widths);
                }
                float top = y;
                float bottom = y - rowHeight;
                horizontal(top, LEFT, LEFT + CONTENT_WIDTH);
                horizontal(bottom, LEFT, LEFT + CONTENT_WIDTH);
                vertical(LEFT, top, bottom);
                vertical(LEFT + widths[0], top, bottom);
                vertical(LEFT + widths[0] + widths[1], top, bottom);
                vertical(LEFT + CONTENT_WIDTH, top, bottom);
                text(String.valueOf(index++), LEFT + 9, top - 18, 8.5f);
                drawLines(mentorLines, LEFT + widths[0] + 5, top - 16, 8.5f);
                drawLines(menteeLines, LEFT + widths[0] + widths[1] + 5, top - 16, 8.5f);
                y = bottom;
            }
            y -= 14;
        }

        private void tableHeader(float[] widths) throws IOException {
            float rowHeight = 32;
            if (y - rowHeight < BOTTOM) newPage();
            float top = y;
            float bottom = y - rowHeight;
            horizontal(top, LEFT, LEFT + CONTENT_WIDTH);
            horizontal(bottom, LEFT, LEFT + CONTENT_WIDTH);
            vertical(LEFT, top, bottom);
            vertical(LEFT + widths[0], top, bottom);
            vertical(LEFT + widths[0] + widths[1], top, bottom);
            vertical(LEFT + CONTENT_WIDTH, top, bottom);
            text("№ п/п", LEFT + 4, top - 19, 8);
            text("Педагог-наставник", LEFT + widths[0] + 5, top - 19, 8);
            text("Наставляемый педагог", LEFT + widths[0] + widths[1] + 5, top - 19, 8);
            y = bottom;
        }

        private void drawLines(List<String> lines, float x, float top, float size) throws IOException {
            float lineY = top;
            for (String line : lines) {
                text(line, x, lineY, size);
                lineY -= size + 3.5f;
            }
        }

        private void horizontal(float y, float x1, float x2) throws IOException {
            stream.moveTo(x1, y);
            stream.lineTo(x2, y);
            stream.stroke();
        }

        private void vertical(float x, float top, float bottom) throws IOException {
            stream.moveTo(x, top);
            stream.lineTo(x, bottom);
            stream.stroke();
        }
    }
}