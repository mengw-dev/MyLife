package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.module.diary.vo.DiaryVO;
import cn.mengw21.mylife.module.event.vo.ImportantEventVO;
import cn.mengw21.mylife.module.knowledge.note.vo.KnowledgeNoteVO;
import cn.mengw21.mylife.module.monthprofile.vo.MonthProfileVO;
import cn.mengw21.mylife.module.stage.vo.LifeStageVO;
import cn.mengw21.mylife.module.study.vo.StudyRecordVO;
import cn.mengw21.mylife.module.yearprofile.vo.YearProfileVO;

import java.io.IOException;
import java.io.Writer;
import java.util.Objects;

final class MarkdownExportWriter {

    private final Writer writer;

    MarkdownExportWriter(Writer writer) {
        this.writer = writer;
    }

    void writeIntroduction(TextExportRequest request) throws IOException {
        writer.write("# MyLife 记录\n\n");
        writeField("开始日期", request.from());
        writeField("结束日期", request.to());
        writeField("知识分类 ID", request.categoryId());
        writer.write("不含媒体原文件。\n\n");
    }

    void startSection(String section) throws IOException {
        String title = switch (section) {
            case "diaries" -> "日记";
            case "studyRecords" -> "学习记录";
            case "events" -> "重要事件";
            case "yearProfiles" -> "年度回顾";
            case "monthProfiles" -> "月度回顾";
            case "knowledge" -> "知识笔记";
            case "stages" -> "人生阶段";
            default -> throw new IllegalArgumentException("Unknown export section: " + section);
        };
        writer.write("## " + title + "\n\n");
    }

    void writeRecord(Object record) throws IOException {
        switch (record) {
            case DiaryVO diary -> {
                writeHeading(diary.title(), diary.recordDate());
                writeField("天气", diary.weatherCode() == null ? null : diary.weatherCode().label());
                writeField("人生阶段 ID", diary.stageId());
                writeBody(diary.content());
            }
            case StudyRecordVO study -> {
                writeHeading(Objects.requireNonNullElse(study.title(), "学习记录"), study.studyDate());
                writeField("人生阶段 ID", study.stageId());
                writeField("关联笔记", study.noteTitleSnapshot());
                writeBody(study.content());
                writeField("我的理解", study.understanding());
                writeField("还想弄明白", study.questions());
            }
            case ImportantEventVO event -> {
                writeHeading(event.title(), event.eventDate());
                writeField("人生阶段 ID", event.stageId());
                writeField("关联日记 ID", event.diaryId());
                writeBody(event.description());
            }
            case YearProfileVO year -> {
                writeHeading(Objects.requireNonNullElse(year.title(), "年度回顾"), year.year());
                writeBody(year.summary());
            }
            case MonthProfileVO month -> {
                writeHeading(Objects.requireNonNullElse(month.title(), "月度回顾"),
                    java.time.YearMonth.of(month.year(), month.month()));
                writeBody(month.summary());
            }
            case KnowledgeNoteVO note -> {
                writeHeading(note.title(), note.createdAt().toLocalDate());
                writeField("知识分类 ID", note.categoryId());
                writeBody(note.contentMarkdown());
            }
            case LifeStageVO stage -> {
                writeHeading(stage.name(), stage.startDate());
                writeField("结束日期", stage.endDate());
                writeBody(stage.description());
            }
            default -> throw new IllegalArgumentException("Unknown record in text export");
        }
    }

    private void writeHeading(String title, Object date) throws IOException {
        String inlineTitle = title.replaceAll("\\s+", " ").replaceAll("([\\\\*{}\\[\\]()#+.!_<>|])", "\\\\$1");
        writer.write("### " + date + " · " + inlineTitle + "\n\n");
    }

    private void writeField(String label, Object value) throws IOException {
        if (value != null && !value.toString().isBlank()) {
            writer.write("**" + label + "** " + value + "\n\n");
        }
    }

    private void writeBody(String body) throws IOException {
        if (body != null && !body.isBlank()) {
            writer.write(body);
        }
        writer.write("\n\n");
    }
}
