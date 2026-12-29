package net.hwyz.iov.cloud.edd.org.service.adapter.web.support;

import lombok.Getter;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipMpt;
import net.hwyz.iov.cloud.edd.org.service.domain.exception.BusinessException;
import net.hwyz.iov.cloud.framework.common.annotation.Excel;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 门店导入 Excel 解析支撑（EDD-ORG-DSN-CR-005）。
 * <p>
 * 表头列名直接复用 {@link DealershipMpt} 上的 {@link Excel} 注解，保证导出、模板与导入解析列一致；
 * createTime 列导入忽略；行解析错误按行收集，交由上层返回行级错误明细。
 *
 * @author hwyz_leo
 */
public final class DealershipExcelImportSupport {

    private DealershipExcelImportSupport() {
    }

    /**
     * 解析导入 Excel
     *
     * @param inputStream Excel 输入流
     * @param clazz       目标 VO 类型
     * @return 数据行列表（空行跳过）
     */
    public static List<ImportRow> parse(InputStream inputStream, Class<DealershipMpt> clazz) {
        Map<String, Field> excelFields = excelFields(clazz);
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BusinessException("导入文件为空或缺少工作表");
            }
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new BusinessException("导入文件表头不能为空，请下载最新导入模板");
            }
            Map<Integer, Field> columnFields = new HashMap<>();
            Integer codeColumn = null;
            for (int i = headerRow.getFirstCellNum(); i >= 0 && i < headerRow.getLastCellNum(); i++) {
                String headerName = cellText(headerRow, i);
                if (headerName == null) {
                    continue;
                }
                Field field = excelFields.get(headerName);
                if (field != null) {
                    columnFields.put(i, field);
                    if ("code".equals(field.getName())) {
                        codeColumn = i;
                    }
                }
            }
            if (columnFields.isEmpty()) {
                throw new BusinessException("导入文件表头不正确，请下载最新导入模板");
            }

            List<ImportRow> rows = new ArrayList<>();
            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (isRowEmpty(row)) {
                    continue;
                }
                ImportRow importRow = new ImportRow();
                importRow.setRowNumber(rowIndex + 1);
                if (codeColumn != null) {
                    importRow.setCode(cellText(row, codeColumn));
                }
                DealershipMpt data;
                try {
                    data = clazz.getDeclaredConstructor().newInstance();
                } catch (Exception e) {
                    throw new BusinessException("导入文件解析失败：" + e.getMessage());
                }
                String error = null;
                for (Map.Entry<Integer, Field> entry : columnFields.entrySet()) {
                    Field field = entry.getValue();
                    // createTime 列仅导出展示，导入忽略
                    if ("createTime".equals(field.getName())) {
                        continue;
                    }
                    String text = cellText(row, entry.getKey());
                    try {
                        Object value = convert(field, text);
                        field.setAccessible(true);
                        field.set(data, value);
                    } catch (Exception e) {
                        String columnName = excelFields.entrySet().stream()
                                .filter(f -> f.getValue().equals(field))
                                .map(Map.Entry::getKey)
                                .findFirst()
                                .orElse(field.getName());
                        error = columnName + "格式不正确" + (e.getMessage() == null ? "" : "：" + e.getMessage());
                        break;
                    }
                }
                importRow.setData(data);
                importRow.setError(error);
                rows.add(importRow);
            }
            return rows;
        } catch (IOException e) {
            throw new BusinessException("导入文件解析失败：" + e.getMessage(), e);
        }
    }

    private static Map<String, Field> excelFields(Class<DealershipMpt> clazz) {
        Map<String, Field> map = new HashMap<>();
        for (Field field : clazz.getDeclaredFields()) {
            Excel excel = field.getAnnotation(Excel.class);
            if (excel != null) {
                map.put(excel.name(), field);
            }
        }
        return map;
    }

    private static Object convert(Field field, String text) {
        if (text == null) {
            return null;
        }
        Class<?> type = field.getType();
        if (type == String.class) {
            return text;
        }
        if (type == Short.class || type == short.class) {
            try {
                return new BigDecimal(text).shortValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IllegalArgumentException("应为整数");
            }
        }
        if (type == Integer.class || type == int.class) {
            try {
                return new BigDecimal(text).intValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new IllegalArgumentException("应为整数");
            }
        }
        if (type == BigDecimal.class) {
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("应为数字");
            }
        }
        if (type == Boolean.class || type == boolean.class) {
            if ("true".equalsIgnoreCase(text)) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase(text)) {
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("仅支持 true/false");
        }
        return text;
    }

    private static String cellText(Row row, int column) {
        if (row == null) {
            return null;
        }
        Cell cell = row.getCell(column);
        if (cell == null) {
            return null;
        }
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            type = cell.getCachedFormulaResultType();
        }
        String value;
        switch (type) {
            case STRING:
                value = cell.getStringCellValue();
                break;
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    value = String.valueOf(cell.getDateCellValue().getTime());
                } else {
                    value = BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
                }
                break;
            case BOOLEAN:
                value = String.valueOf(cell.getBooleanCellValue());
                break;
            case BLANK:
            default:
                return null;
        }
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isRowEmpty(Row row) {
        if (row == null) {
            return true;
        }
        for (int i = row.getFirstCellNum(); i >= 0 && i < row.getLastCellNum(); i++) {
            if (cellText(row, i) != null) {
                return false;
            }
        }
        return true;
    }

    /**
     * 导入数据行
     */
    @Getter
    public static class ImportRow {
        private int rowNumber;
        private String code;
        private DealershipMpt data;
        private String error;

        public void setRowNumber(int rowNumber) {
            this.rowNumber = rowNumber;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public void setData(DealershipMpt data) {
            this.data = data;
        }

        public void setError(String error) {
            this.error = error;
        }
    }
}
