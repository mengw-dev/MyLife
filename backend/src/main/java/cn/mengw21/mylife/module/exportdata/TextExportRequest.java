package cn.mengw21.mylife.module.exportdata;

import cn.mengw21.mylife.common.api.ApiResponse;
import cn.mengw21.mylife.common.exception.BusinessException;
import cn.mengw21.mylife.common.util.RecordDates;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record TextExportRequest(
    Format format,
    List<String> include,
    LocalDate from,
    LocalDate to,
    Long categoryId
) {
    private static final Set<String> FIELDS = Set.of("format", "include", "from", "to", "categoryId");
    private static final Set<String> SECTIONS = Set.of("diaries", "studyRecords", "events", "yearProfiles", "monthProfiles", "knowledge", "stages");

    public enum Format { JSON, MARKDOWN }

    static TextExportRequest fromJson(JsonNode request) {
        if (!request.isObject()) {
            throw invalidRequest();
        }
        var fields = request.fieldNames();
        while (fields.hasNext()) {
            if (!FIELDS.contains(fields.next())) {
                throw invalidRequest();
            }
        }
        Format format = switch (request.path("format").asText()) {
            case "json" -> Format.JSON;
            case "markdown" -> Format.MARKDOWN;
            default -> throw invalidRequest();
        };
        var sections = request.path("include");
        if (!sections.isArray() || sections.isEmpty() || sections.size() > SECTIONS.size()) {
            throw invalidRequest();
        }
        var include = new LinkedHashSet<String>();
        for (JsonNode section : sections) {
            if (!section.isTextual() || !SECTIONS.contains(section.textValue()) || !include.add(section.textValue())) {
                throw invalidRequest();
            }
        }
        LocalDate from = readDate(request, "from");
        LocalDate to = readDate(request, "to");
        RecordDates.validateRange(from, to);
        Long categoryId = readCategoryId(request);
        if (categoryId != null && !include.contains("knowledge")) {
            throw invalidRequest();
        }
        return new TextExportRequest(format, List.copyOf(include), from, to, categoryId);
    }

    private static LocalDate readDate(JsonNode request, String field) {
        JsonNode value = request.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (!value.isTextual() || !value.textValue().matches("[1-9][0-9]{3}-[0-9]{2}-[0-9]{2}")) {
            throw invalidRequest();
        }
        try {
            return LocalDate.parse(value.textValue());
        } catch (DateTimeParseException cause) {
            throw invalidRequest();
        }
    }

    private static Long readCategoryId(JsonNode request) {
        JsonNode value = request.path("categoryId");
        if (value.isMissingNode()) {
            return null;
        }
        if (!value.isTextual() || !value.textValue().matches("[1-9][0-9]{0,18}")) {
            throw invalidRequest();
        }
        try {
            return Long.valueOf(value.textValue());
        } catch (NumberFormatException cause) {
            throw invalidRequest();
        }
    }

    private static BusinessException invalidRequest() {
        return new BusinessException(ApiResponse.PARAM_ERROR, "请选择有效的导出格式和范围");
    }
}
