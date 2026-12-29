package net.hwyz.iov.cloud.edd.org.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 门店导入结果
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DealershipImportResult {

    /**
     * 总数据行数
     */
    private Integer total;

    /**
     * 成功行数
     */
    private Integer successCount;

    /**
     * 失败行数
     */
    private Integer failedCount;

    /**
     * 行级错误明细
     */
    @Builder.Default
    private List<ImportError> errors = new ArrayList<>();

    /**
     * 导入行级错误
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ImportError {

        /**
         * Excel 行号（含表头偏移）
         */
        private Integer row;

        /**
         * 门店代码
         */
        private String code;

        /**
         * 错误信息
         */
        private String message;
    }
}
