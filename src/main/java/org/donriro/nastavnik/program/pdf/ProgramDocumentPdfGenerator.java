package org.donriro.nastavnik.program.pdf;

import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.donriro.nastavnik.event.status.EventFormat;
import org.donriro.nastavnik.program.dto.response.ProgramEventResponse;
import org.donriro.nastavnik.program.entity.*;
import org.donriro.nastavnik.program.status.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ProgramDocumentPdfGenerator {

    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();

    private static final float LEFT_MARGIN = 50;
    private static final float RIGHT_MARGIN = 50;
    private static final float TOP_MARGIN = 55;
    private static final float BOTTOM_MARGIN = 50;

    private static final float CONTENT_WIDTH = PAGE_WIDTH - LEFT_MARGIN - RIGHT_MARGIN;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    /**
     * Генерирует PDF по завершённой ППН.
     *
     * Файл формируется в памяти и не сохраняется на сервере.
     */
    public byte[] generate(
            MentorshipProgram program,
            List<ProgramStage> stages,
            List<ProgramTask> tasks,
            List<ProfessionalDeficit> deficits,
            List<ProgramEvent> events,
            Map<Long, List<ProgramTaskMaterial>> materialsByTask,
            Map<Long, List<ProgramTaskEvent>> taskEventsByTask,
            Map<Long, ProgramEventResponse.EventDetailsResponse> eventDetails
    ) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {

            PDType0Font font;

            try (InputStream fontStream = new ClassPathResource("fonts/NotoSans-Regular.ttf").getInputStream()) {
                font = PDType0Font.load(document, fontStream);
            }

            PdfWriter writer = new PdfWriter(document, font);

            writeTitlePage(writer, program);
            writer.reserveContentsPage();

            writeParticipants(writer, program);
            writeProgramInformation(writer, program);
            writeDeficits(writer, deficits);
            writeStages(writer, stages);
            writeTasks(writer, stages, tasks, materialsByTask, taskEventsByTask);
            writeEvents(writer, events, eventDetails);
            writeProfessionalDevelopment(writer, deficits, tasks, events);
            writeConclusion(writer, program);

            writer.closePage();
            writer.writeContentsPage();

            configureMetadata(document, program);
            addPageNumbers(document, font);

            document.save(outputStream);

            return outputStream.toByteArray();

        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось сформировать PDF-документ ППН.", exception);
        }
    }

    /**
     * Заполняет метаданные PDF-документа.
     */
    private void configureMetadata(PDDocument document, MentorshipProgram program) {
        PDDocumentInformation information = document.getDocumentInformation();

        information.setTitle(program.getTitle());
        information.setAuthor("Наставник+");
        information.setSubject("Программа профессионального наставничества");
        information.setCreator("ЦОР «Адресное наставничество»");
        information.setCreationDate(Calendar.getInstance());
    }

    /**
     * Добавляет верхний колонтитул и нумерацию страниц.
     */
    private void addPageNumbers(PDDocument document, PDType0Font font) throws IOException {
        int totalPages = document.getNumberOfPages();

        for (int pageIndex = 0; pageIndex < totalPages; pageIndex++) {
            PDPage page = document.getPage(pageIndex);

            try (PDPageContentStream stream = new PDPageContentStream(
                    document,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
            )) {
                // Верхний колонтитул.
                stream.beginText();
                stream.setFont(font, 8);
                stream.newLineAtOffset(LEFT_MARGIN, PAGE_HEIGHT - 28);
                stream.showText("Наставник+ | Программа профессионального наставничества");
                stream.endText();

                // Разделительная линия сверху.
                stream.moveTo(LEFT_MARGIN, PAGE_HEIGHT - 38);
                stream.lineTo(PAGE_WIDTH - RIGHT_MARGIN, PAGE_HEIGHT - 38);
                stream.stroke();

                // Разделительная линия снизу.
                stream.moveTo(LEFT_MARGIN, 42);
                stream.lineTo(PAGE_WIDTH - RIGHT_MARGIN, 42);
                stream.stroke();

                // Номер страницы.
                String pageNumber = (pageIndex + 1) + " / " + totalPages;

                float textWidth = font.getStringWidth(pageNumber) / 1000 * 8;
                float x = (PAGE_WIDTH - textWidth) / 2;

                stream.beginText();
                stream.setFont(font, 8);
                stream.newLineAtOffset(x, 27);
                stream.showText(pageNumber);
                stream.endText();
            }
        }
    }

    /**
     * Титульная страница.
     */
    private void writeTitlePage(PdfWriter writer, MentorshipProgram program) throws IOException {
        writer.heading("ПРОГРАММА ПРОФЕССИОНАЛЬНОГО НАСТАВНИЧЕСТВА", 19);
        writer.emptyLine();

        writer.centered(program.getTitle(), 15);
        writer.emptyLine();
        writer.emptyLine();

        writer.paragraph("Учебный год: " + program.getMentorship().getAcademicYear().getName());
        writer.paragraph("Наставник: " + fullName(program.getMentorship().getMentor()));
        writer.paragraph("Наставляемый: " + fullName(program.getMentorship().getMentee()));
        writer.paragraph("Период реализации: "
                + formatDate(program.getStartDate())
                + " — "
                + formatDate(program.getEndDate()));
        writer.paragraph("Дата завершения: " + formatDate(program.getCompletedAt().atZone(ZoneId.systemDefault()).toLocalDate()));
        writer.emptyLine();
        writer.paragraph("Тип завершения: " + completionTypeLabel(program.getCompletionType()));
        writer.nextPage();
    }

    /**
     * Информация об участниках.
     */
    private void writeParticipants(PdfWriter writer, MentorshipProgram program) throws IOException {
        writer.section("1. Участники программы");
        writer.subheading("Наставник");
        writer.paragraph("ФИО: " + fullName(program.getMentorship().getMentor()));
        writer.paragraph("Электронная почта: " + program.getMentorship().getMentor().getEmail());
        writer.emptyLine();
        writer.subheading("Наставляемый");
        writer.paragraph("ФИО: " + fullName(program.getMentorship().getMentee()));
        writer.paragraph("Электронная почта: " + program.getMentorship().getMentee().getEmail());
        writer.emptyLine();
        writer.paragraph("Куратор программы: " + program.getCuratorName());
    }

    /**
     * Общая информация о программе.
     */
    private void writeProgramInformation(PdfWriter writer, MentorshipProgram program) throws IOException {
        writer.section("2. Общая информация о программе");
        writer.subheading("Название программы");
        writer.paragraph(program.getTitle());
        writer.subheading("Цель программы");
        writer.paragraph(program.getGoal());
    }

    /**
     * Профессиональные дефициты.
     */
    private void writeDeficits(PdfWriter writer, List<ProfessionalDeficit> deficits) throws IOException {
        writer.section("3. Профессиональные дефициты");
        if (deficits.isEmpty()) {
            writer.paragraph("Профессиональные дефициты не указаны.");
            return;
        }
        int number = 1;
        for (ProfessionalDeficit deficit : deficits) {
            writer.subheading(number++ + ". " + deficit.getTitle());
            writer.paragraph("Статус: " + deficitStatusLabel(deficit.getStatus()));
            writer.paragraph("Описание трудности: " + deficit.getDescription());
            writer.paragraph("Текущий уровень: " + deficit.getDiagnosticResult());
            writer.paragraph("Целевой результат: " + deficit.getTargetResult());
            if (deficit.getPriority() != null) {
                writer.paragraph("Приоритет: " + deficit.getPriority());
            }
            writer.emptyLine();
        }
    }

    /**
     * Этапы программы.
     */
    private void writeStages(PdfWriter writer, List<ProgramStage> stages) throws IOException {
        writer.section("4. Этапы программы");
        for (ProgramStage stage : stages) {
            writer.subheading(stage.getTitle());
            writer.paragraph("Тип этапа: " + stageTypeLabel(stage.getStageType()));
            writer.paragraph("Период: "
                    + formatDate(stage.getStartDate())
                    + " — "
                    + formatDate(stage.getEndDate()));
            writeOptional(writer, "Описание", stage.getDescription());
            writeOptional(writer, "Направления работы", stage.getDirections());
            writeOptional(writer, "Деятельность наставника", stage.getMentorActivities());
            writeOptional(writer, "Деятельность наставляемого", stage.getMenteeActivities());
            writeOptional(writer, "Ожидаемые результаты", stage.getExpectedResults());
            writer.emptyLine();
        }
    }

    /**
     * Задачи и результаты их выполнения.
     */
    private void writeTasks(
            PdfWriter writer,
            List<ProgramStage> stages,
            List<ProgramTask> tasks,
            Map<Long, List<ProgramTaskMaterial>> materialsByTask,
            Map<Long, List<ProgramTaskEvent>> taskEventsByTask
    ) throws IOException {
        writer.section("5. План работы и результаты выполнения задач");
        if (tasks.isEmpty()) {
            writer.paragraph("В программе отсутствуют задачи.");
            return;
        }
        for (ProgramStage stage : stages) {
            List<ProgramTask> stageTasks = tasks.stream()
                    .filter(task -> task.getStage().getId().equals(stage.getId()))
                    .toList();

            if (stageTasks.isEmpty()) {
                continue;
            }

            writer.subheading(stage.getTitle());

            int number = 1;

            for (ProgramTask task : stageTasks) {
                writer.subheading(number++ + ". " + task.getTitle());
                writer.paragraph("Статус: " + taskStatusLabel(task.getStatus()));
                writer.paragraph("Срок выполнения: "
                        + formatDate(task.getStartDate())
                        + " — "
                        + formatDate(task.getDueDate()));
                writeOptional(writer, "Направление", task.getDirection());
                writeOptional(writer, "Описание", task.getDescription());
                writeOptional(writer, "Цель задачи", task.getGoal());
                writeOptional(writer, "Действия наставника", task.getMentorActivity());
                writeOptional(writer, "Действия наставляемого", task.getMenteeActivity());
                writer.paragraph("Ожидаемый результат: " + task.getExpectedResult());
                writeOptional(writer, "Полученный результат", task.getActualResult());
                writeOptional(writer, "Описание выполнения", task.getExecutionDescription());
                writeOptional(writer, "Комментарий наставника", task.getReviewComment());
                writeTaskMaterials(writer, materialsByTask.get(task.getId()));
                writeTaskEvents(writer, taskEventsByTask.get(task.getId()));
                writer.emptyLine();
            }
        }
    }

    /**
     * Ссылки на методические материалы и результаты работ.
     */
    private void writeTaskMaterials(PdfWriter writer, List<ProgramTaskMaterial> materials) throws IOException {
        if (materials == null || materials.isEmpty()) {
            return;
        }
        writer.paragraph("Материалы и результаты:");

        for (ProgramTaskMaterial material : materials) {
            writer.paragraph("- "
                    + materialTypeLabel(material.getMaterialType())
                    + ": "
                    + material.getTitle()
                    + " — "
                    + material.getUrl());
        }
    }

    /**
     * Мероприятия, связанные с конкретной задачей.
     */
    private void writeTaskEvents(PdfWriter writer, List<ProgramTaskEvent> taskEvents) throws IOException {
        if (taskEvents == null || taskEvents.isEmpty()) {
            return;
        }
        writer.paragraph("Связанные мероприятия:");
        for (ProgramTaskEvent taskEvent : taskEvents) {
            writer.paragraph("- " + taskEvent.getProgramEvent().getEvent().getName());
        }
    }

    /**
     * Мероприятия, включённые в ППН.
     */
    private void writeEvents(
            PdfWriter writer,
            List<ProgramEvent> events,
            Map<Long, ProgramEventResponse.EventDetailsResponse> eventDetails
    ) throws IOException {
        writer.section("6. Мероприятия программы");

        if (events.isEmpty()) {
            writer.paragraph("Мероприятия в программу не добавлялись.");
            return;
        }

        int number = 1;

        for (ProgramEvent programEvent : events) {
            var event = programEvent.getEvent();

            writer.subheading(number++ + ". " + event.getName());
            writer.paragraph("Дата проведения: "
                    + event.getStartAt()
                    + " — "
                    + event.getEndAt());
            writer.paragraph("Уровень: " + event.getLevel());
            writer.paragraph("Формат: " + eventFormatLabel(event.getFormat()));
            writeOptional(writer, "Место проведения", event.getLocation());
            writeOptional(writer, "Описание", event.getDescription());
            writeOptional(writer, "Организатор", event.getOrganizerOrganizationName());
            writeOptional(writer, "Ответственное лицо", event.getOrganizerPersonName());

            ProgramEventResponse.EventDetailsResponse details = eventDetails.get(event.getId());

            if (details != null) {
                if (!details.speakers().isEmpty()) {
                    writer.paragraph("Спикеры:");

                    for (var speaker : details.speakers()) {
                        writer.paragraph("- " + speaker.fullName()
                                + (speaker.position() == null
                                ? ""
                                : ", " + speaker.position()));
                    }
                }

                if (!details.materialLinks().isEmpty()) {
                    writer.paragraph("Материалы мероприятия:");

                    for (var material : details.materialLinks()) {
                        writer.paragraph("- "
                                + material.name()
                                + " — "
                                + material.url());
                    }
                }
            }

            writeOptional(writer, "Результат участия", programEvent.getParticipationResult());
            writeOptional(writer, "Примечания", programEvent.getNotes());
            writer.emptyLine();
        }
    }

    /**
     * Итоговое заключение.
     */
    private void writeConclusion(PdfWriter writer, MentorshipProgram program) throws IOException {
        writer.section("8. Итоговое заключение и рекомендации");
        writeOptional(writer, "Заключение наставника", program.getFinalConclusion());

        if (program.getCompletionType() == ProgramCompletionType.EARLY_TERMINATION) {
            writeOptional(writer, "Причина досрочного завершения", program.getCompletionReason());
        }
    }

    private void writeOptional(PdfWriter writer, String title, String value) throws IOException {
        if (value != null && !value.isBlank()) {
            writer.paragraph(title + ": " + value);
        }
    }

    private String fullName(org.donriro.nastavnik.user.entity.User user) {
        return String.join(" ",
                        user.getLastName(),
                        user.getFirstName(),
                        user.getMiddleName() == null ? "" : user.getMiddleName())
                .trim()
                .replaceAll("\\s+", " ");
    }

    private String formatDate(LocalDate date) {
        return date == null ? "не указана" : date.format(DATE_FORMAT);
    }

    private String completionTypeLabel(ProgramCompletionType type) {
        if (type == null) {
            return "не указан";
        }

        return switch (type) {
            case SUCCESSFUL -> "Успешное завершение";
            case EARLY_TERMINATION -> "Досрочное завершение";
        };
    }

    private String stageTypeLabel(ProgramStageType type) {
        return switch (type) {
            case ADAPTATION -> "Адаптационный";
            case MAIN -> "Основной";
            case CONTROL_EVALUATION -> "Контрольно-оценочный";
        };
    }

    private String taskStatusLabel(ProgramTaskStatus status) {
        return switch (status) {
            case PLANNED -> "Запланирована";
            case IN_PROGRESS -> "В работе";
            case SUBMITTED -> "Отправлена на проверку";
            case REVISION_REQUIRED -> "Возвращена на доработку";
            case COMPLETED -> "Завершена";
        };
    }

    private String deficitStatusLabel(ProfessionalDeficitStatus status) {
        return switch (status) {
            case PENDING_REVIEW -> "Ожидает согласования";
            case REVISION_REQUIRED -> "Возвращён на доработку";
            case APPROVED -> "Согласован";
            case REJECTED -> "Отклонён";
        };
    }

    private String materialTypeLabel(ProgramTaskMaterialType type) {
        return switch (type) {
            case REFERENCE -> "Методический материал";
            case WORK_RESULT -> "Результат работы";
        };
    }

    private String eventFormatLabel(EventFormat format) {
        return switch (format) {
            case ONLINE -> "Онлайн";
            case OFFLINE -> "Очно";
            case HYBRID -> "Гибридный";
        };
    }

    /**
     * Небольшой помощник для размещения текста и переноса страниц.
     */
    private static class PdfWriter {

        private final PDDocument document;
        private final PDType0Font font;private PDPage contentsPage;
        private final List<SectionEntry> sections = new java.util.ArrayList<>();

        private PDPage page;
        private PDPageContentStream contentStream;
        private float y;

        private record SectionEntry(String title, int pageNumber) {
        }

        private PdfWriter(PDDocument document, PDType0Font font) throws IOException {
            this.document = document;
            this.font = font;
            nextPage();
        }

        private void nextPage() throws IOException {
            closePage();

            page = new PDPage(PDRectangle.A4);
            document.addPage(page);

            contentStream = new PDPageContentStream(document, page);
            y = PAGE_HEIGHT - TOP_MARGIN;
        }

        private void closePage() throws IOException {
            if (contentStream != null) {
                contentStream.close();
                contentStream = null;
            }
        }

        private void section(String value) throws IOException {
            ensureSpace(35);
            y -= 8;

            sections.add(new SectionEntry(value, document.getNumberOfPages()));

            drawLine(value, 15, 21);
            y -= 8;
        }

        private void heading(String value, float size) throws IOException {
            drawParagraph(value, size, size + 8, true);
        }

        private void subheading(String value) throws IOException {
            drawParagraph(value, 11.5f, 17, true);
        }

        private void paragraph(String value) throws IOException {
            if (value == null || value.isBlank()) {
                return;
            }

            drawParagraph(value, 9.5f, 14, false);
        }

        private void centered(String value, float size) throws IOException {
            float textWidth = font.getStringWidth(value) / 1000 * size;
            float x = Math.max(LEFT_MARGIN, (PAGE_WIDTH - textWidth) / 2);

            ensureSpace(size + 12);

            contentStream.beginText();
            contentStream.setFont(font, size);
            contentStream.newLineAtOffset(x, y);
            contentStream.showText(value);
            contentStream.endText();

            y -= size + 12;
        }

        private void emptyLine() throws IOException {
            ensureSpace(10);
            y -= 10;
        }

        private void drawParagraph(
                String value,
                float size,
                float leading,
                boolean bold
        ) throws IOException {
            if (value == null || value.isBlank()) {
                return;
            }

            String[] words = value.replace('\n', ' ').split("\\s+");
            StringBuilder line = new StringBuilder();

            for (String word : words) {
                String candidate = line.isEmpty() ? word : line + " " + word;

                float width = font.getStringWidth(candidate) / 1000 * size;

                if (width > CONTENT_WIDTH && !line.isEmpty()) {
                    drawLine(line.toString(), size, leading);
                    line.setLength(0);
                }

                if (font.getStringWidth(word) / 1000 * size > CONTENT_WIDTH) {
                    for (int offset = 0; offset < word.length();) {
                        int end = offset;
                        StringBuilder part = new StringBuilder();

                        while (end < word.length()) {
                            int codePoint = word.codePointAt(end);
                            String symbol = new String(Character.toChars(codePoint));

                            float nextWidth = font.getStringWidth(part + symbol) / 1000 * size;

                            if (nextWidth > CONTENT_WIDTH && !part.isEmpty()) {
                                break;
                            }

                            part.append(symbol);
                            end += Character.charCount(codePoint);
                        }

                        if (!line.isEmpty()) {
                            drawLine(line.toString(), size, leading);
                            line.setLength(0);
                        }

                        drawLine(part.toString(), size, leading);
                        offset = end;
                    }

                    continue;
                }

                if (!line.isEmpty()) {
                    line.append(' ');
                }

                line.append(word);
            }

            if (!line.isEmpty()) {
                drawLine(line.toString(), size, leading);
            }
        }

        private void drawLine(String value, float size, float leading) throws IOException {
            ensureSpace(leading);

            contentStream.beginText();
            contentStream.setFont(font, size);
            contentStream.newLineAtOffset(LEFT_MARGIN, y);
            contentStream.showText(value);
            contentStream.endText();

            y -= leading;
        }

        private void ensureSpace(float requiredHeight) throws IOException {
            if (y - requiredHeight < BOTTOM_MARGIN) {
                nextPage();
            }
        }

        /**
         * Резервирует страницу оглавления сразу после титульного листа.
         */
        private void reserveContentsPage() throws IOException {
            contentsPage = page;
            nextPage();
        }

        /**
         * Заполняет ранее зарезервированную страницу оглавления.
         */
        private void writeContentsPage() throws IOException {
            if (contentsPage == null) {
                return;
            }

            try (PDPageContentStream stream = new PDPageContentStream(document, contentsPage)) {
                float currentY = PAGE_HEIGHT - TOP_MARGIN;

                stream.beginText();
                stream.setFont(font, 18);
                stream.newLineAtOffset(LEFT_MARGIN, currentY);
                stream.showText("Оглавление");
                stream.endText();

                currentY -= 35;

                for (int index = 0; index < sections.size(); index++) {
                    SectionEntry entry = sections.get(index);

                    String title = entry.title();
                    String number = String.valueOf(entry.pageNumber());

                    float titleSize = 10;
                    float numberSize = 10;
                    float numberWidth = font.getStringWidth(number) / 1000 * numberSize;
                    float titleWidth = font.getStringWidth(title) / 1000 * titleSize;
                    float availableWidth = CONTENT_WIDTH - numberWidth - 20;

                    // Названия разделов должны помещаться в одну строку.
                    if (titleWidth > availableWidth) {
                        throw new IllegalStateException("Название раздела слишком длинное для оглавления: " + title);
                    }

                    stream.beginText();
                    stream.setFont(font, titleSize);
                    stream.newLineAtOffset(LEFT_MARGIN, currentY);
                    stream.showText((index + 1) + ". " + title);
                    stream.endText();

                    stream.beginText();
                    stream.setFont(font, numberSize);
                    stream.newLineAtOffset(PAGE_WIDTH - RIGHT_MARGIN - numberWidth, currentY);
                    stream.showText(number);
                    stream.endText();

                    currentY -= 24;
                }
            }
        }

        /**
         * Формирует сводный раздел о профессиональном развитии наставляемого.
         *
         * Используются только сведения, уже зафиксированные в ППН.
         */
        private void writeProfessionalDevelopment(
                PdfWriter writer,
                List<ProfessionalDeficit> deficits,
                List<ProgramTask> tasks,
                List<ProgramEvent> events
        ) throws IOException {
            writer.section("7. Профессиональное развитие наставляемого");

            writer.paragraph(
                    "В данном разделе представлены согласованные профессиональные дефициты, "
                            + "результаты выполненных задач и результаты участия в мероприятиях."
            );
            writer.emptyLine();

            // Достигнутые результаты по профессиональным дефицитам.
            writer.subheading("Профессиональные дефициты и целевые результаты");

            List<ProfessionalDeficit> approvedDeficits = deficits.stream()
                    .filter(deficit -> deficit.getStatus() == ProfessionalDeficitStatus.APPROVED)
                    .toList();

            if (approvedDeficits.isEmpty()) {
                writer.paragraph("Согласованные профессиональные дефициты отсутствуют.");
            } else {
                for (ProfessionalDeficit deficit : approvedDeficits) {
                    writer.subheading(deficit.getTitle());
                    writer.paragraph("Исходный уровень: " + deficit.getDiagnosticResult());
                    writer.paragraph("Целевой результат: " + deficit.getTargetResult());
                }
            }

            writer.emptyLine();

            // Результаты выполнения задач.
            writer.subheading("Достигнутые результаты по задачам");

            List<ProgramTask> completedTasks = tasks.stream()
                    .filter(task -> task.getStatus() == ProgramTaskStatus.COMPLETED)
                    .toList();

            if (completedTasks.isEmpty()) {
                writer.paragraph("Завершённые задачи отсутствуют.");
            } else {
                for (ProgramTask task : completedTasks) {
                    writer.subheading(task.getTitle());
                    writeOptional(writer, "Цель", task.getGoal());
                    writeOptional(writer, "Ожидаемый результат", task.getExpectedResult());
                    writeOptional(writer, "Полученный результат", task.getActualResult());
                    writeOptional(writer, "Описание выполнения", task.getExecutionDescription());
                }
            }

            writer.emptyLine();

            // Практическая деятельность в рамках мероприятий.
            writer.subheading("Профессиональная деятельность в рамках мероприятий");

            List<ProgramEvent> eventsWithResults = events.stream()
                    .filter(event -> event.getParticipationResult() != null && !event.getParticipationResult().isBlank())
                    .toList();

            if (eventsWithResults.isEmpty()) {
                writer.paragraph("Результаты участия в мероприятиях не зафиксированы.");
            } else {
                for (ProgramEvent programEvent : eventsWithResults) {
                    writer.subheading(programEvent.getEvent().getName());
                    writeOptional(writer, "Результат участия", programEvent.getParticipationResult());
                    writeOptional(writer, "Примечания", programEvent.getNotes());
                }
            }
        }
    }
}