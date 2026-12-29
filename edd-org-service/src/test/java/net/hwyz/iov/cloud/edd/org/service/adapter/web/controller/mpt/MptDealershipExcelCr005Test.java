package net.hwyz.iov.cloud.edd.org.service.adapter.web.controller.mpt;

import net.hwyz.iov.cloud.edd.org.api.vo.DealershipImportResult;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipMpt;
import net.hwyz.iov.cloud.edd.org.service.application.service.DealershipAppService;
import net.hwyz.iov.cloud.edd.org.service.application.service.OrgAppService;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.mapper.DealershipMapper;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;
import net.hwyz.iov.cloud.framework.common.bean.ApiResponse;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * EDD-ORG-DSN-CR-005 §4.7：门店导出、导入模板、导入（仅新增/原子失败/行级错误/1000行上限）测试。
 */
class MptDealershipExcelCr005Test {

    private static final List<String> HEADERS = List.of(
            "门店代码", "门店名称", "简称", "英文名称", "曾用名称", "经营类型", "服务类型", "注册资金",
            "展厅面积", "占地面积", "经营范围", "营业时间", "门店地址", "经度", "纬度",
            "大区代码", "小区代码", "组织代码", "省级行政区代码", "地区级行政区代码", "县级行政区代码",
            "传真", "电话", "手机", "邮编", "电子邮箱", "服务电话", "法人", "店长",
            "门店状态", "是否启用", "排序", "备注", "创建时间");

    private DealershipMapper mapper;
    private DealershipAppService realAppService;
    private MptDealershipController controller;

    @BeforeEach
    void setUp() {
        mapper = mock(DealershipMapper.class);
        realAppService = new DealershipAppService(mapper);
        controller = new MptDealershipController(mock(OrgAppService.class), realAppService);
    }

    @Test
    @DisplayName("导出：与列表同口径筛选，34 列表头齐全且固定枚举值，不含 id/审计列")
    void exportHeadersFiltersAndEnumValues() throws Exception {
        DealershipAppService mockAppService = mock(DealershipAppService.class);
        MptDealershipController exportController = new MptDealershipController(mock(OrgAppService.class), mockAppService);
        DealershipPo po = fullPo();
        when(mockAppService.search(eq("SHDE01"), eq("上海"), eq("R1"), eq("A1"), eq("310000"), eq("310100"),
                eq("310105"), eq("ORG1"), eq("S"), eq("5"), eq(Boolean.TRUE), any(), any()))
                .thenReturn(List.of(po));

        DealershipMpt query = DealershipMpt.builder()
                .code("SHDE01").name("上海").regionCode("R1").areaCode("A1")
                .provinceCode("310000").cityCode("310100").countyCode("310105").orgCode("ORG1")
                .serviceType("S").state("5").enable(true).build();
        MockHttpServletResponse response = new MockHttpServletResponse();
        exportController.export(response, query);

        verify(mockAppService).search(eq("SHDE01"), eq("上海"), eq("R1"), eq("A1"), eq("310000"), eq("310100"),
                eq("310105"), eq("ORG1"), eq("S"), eq("5"), eq(Boolean.TRUE), any(), any());
        byte[] content = response.getContentAsByteArray();
        assertThat(content).isNotEmpty();
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertThat(sheet.getPhysicalNumberOfRows()).isEqualTo(2);
            assertThat(sheet.getSheetName()).isEqualTo("门店信息");
            assertThat(headers(sheet)).containsExactlyElementsOf(HEADERS);
            assertThat(headers(sheet)).doesNotContain("id", "ID", "创建者", "修改者", "记录版本", "是否有效");
            Row data = sheet.getRow(1);
            assertThat(cell(data, 0)).isEqualTo("SHDE01");
            assertThat(cell(data, 1)).isEqualTo("上海交付门店");
            assertThat(cell(data, 5)).isEqualTo("1");
            assertThat(cell(data, 6)).isEqualTo("S,D");
            assertThat(cell(data, 7)).isEqualTo("1000.00");
            assertThat(cell(data, 11)).isEqualTo("09:00-18:00,22:00-02:00");
            assertThat(cell(data, 29)).isEqualTo("5");
            assertThat(cell(data, 30)).isEqualTo("true");
            assertThat(cell(data, 33)).isNotBlank();
        }
    }

    @Test
    @DisplayName("导出：enable=false/storeFormat=2/state=0 输出固定枚举值；无数据仅表头")
    void exportBooleanAndEmptyResult() throws Exception {
        DealershipAppService mockAppService = mock(DealershipAppService.class);
        MptDealershipController exportController = new MptDealershipController(mock(OrgAppService.class), mockAppService);
        DealershipPo po = fullPo();
        po.setStoreFormat((short) 2);
        po.setState("0");
        po.setEnable(false);
        when(mockAppService.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(po));
        MockHttpServletResponse response = new MockHttpServletResponse();
        exportController.export(response, new DealershipMpt());
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            Row data = workbook.getSheetAt(0).getRow(1);
            assertThat(cell(data, 5)).isEqualTo("2");
            assertThat(cell(data, 29)).isEqualTo("0");
            assertThat(cell(data, 30)).isEqualTo("false");
        }

        when(mockAppService.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());
        MockHttpServletResponse emptyResponse = new MockHttpServletResponse();
        exportController.export(emptyResponse, new DealershipMpt());
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(emptyResponse.getContentAsByteArray()))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertThat(sheet.getPhysicalNumberOfRows()).isEqualTo(1);
            assertThat(headers(sheet)).containsExactlyElementsOf(HEADERS);
        }
    }

    @Test
    @DisplayName("导出：非法 serviceType/state 筛选值拒绝且不执行全量导出")
    void exportRejectsInvalidFilters() {
        DealershipAppService mockAppService = mock(DealershipAppService.class);
        MptDealershipController exportController = new MptDealershipController(mock(OrgAppService.class), mockAppService);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> exportController.export(response,
                DealershipMpt.builder().serviceType("X").build()))
                .isInstanceOf(net.hwyz.iov.cloud.edd.org.service.domain.exception.BusinessException.class)
                .hasMessageContaining("服务类型筛选值非法，仅支持 S/D/A");
        assertThatThrownBy(() -> exportController.export(response,
                DealershipMpt.builder().state("9").build()))
                .isInstanceOf(net.hwyz.iov.cloud.edd.org.service.domain.exception.BusinessException.class)
                .hasMessageContaining("门店状态筛选值非法，仅支持 0-5");
        org.mockito.Mockito.verifyNoInteractions(mockAppService);
        assertThat(response.getContentAsByteArray()).isEmpty();
    }

    @Test
    @DisplayName("导入模板：返回 xlsx，表头与导入解析列一致，含必填/枚举说明与下拉")
    void importTemplateHeadersAndValidation() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        controller.importTemplate(response);
        assertThat(response.getContentAsByteArray()).isNotEmpty();
        String disposition = response.getHeader("Content-Disposition");
        assertThat(disposition).isNotNull();
        assertThat(URLDecoder.decode(disposition, StandardCharsets.UTF_8)).contains("门店信息导入模板.xlsx");

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertThat(sheet.getSheetName()).isEqualTo("门店信息");
            assertThat(headers(sheet)).containsExactlyElementsOf(HEADERS);
            List<? extends DataValidation> validations = sheet.getDataValidations();
            assertThat(validations).isNotEmpty();
            DataValidation storeFormat = validationAt(validations, 5);
            assertThat(storeFormat).isNotNull();
            assertThat(Arrays.asList(storeFormat.getValidationConstraint().getExplicitListValues()))
                    .containsExactlyInAnyOrder("1", "2", "3");
            DataValidation state = validationAt(validations, 29);
            assertThat(state).isNotNull();
            assertThat(Arrays.asList(state.getValidationConstraint().getExplicitListValues()))
                    .containsExactlyInAnyOrder("0", "1", "2", "3", "4", "5");
            DataValidation enable = validationAt(validations, 30);
            assertThat(enable).isNotNull();
            assertThat(Arrays.asList(enable.getValidationConstraint().getExplicitListValues()))
                    .containsExactlyInAnyOrder("true", "false");
            DataValidation code = validationAt(validations, 0);
            assertThat(code).isNotNull();
            assertThat(code.getPromptBoxText()).contains("必填");
        }
    }

    @Test
    @DisplayName("导入合法文件：仅新增、createTime 列忽略、成功返回 total/successCount")
    void importValidRowsSuccess() throws Exception {
        when(mapper.countByCodeIncludingInvalid("SHDE01", null)).thenReturn(0);
        when(mapper.countByCodeIncludingInvalid("SHDE02", null)).thenReturn(0);
        when(mapper.batchInsertPo(anyList())).thenReturn(2);

        Map<String, String> row1 = validRow("SHDE01");
        row1.put("简称", "沪交付");
        row1.put("经营类型", "2");
        row1.put("是否启用", "TRUE");
        row1.put("创建时间", "not-a-date-should-be-ignored");
        row1.put("营业时间", "09:00-18:00,22:00-02:00");
        Map<String, String> row2 = validRow("SHDE02");
        row2.put("服务类型", "A,S,D");
        row2.put("是否启用", "false");
        row2.put("排序", "7");

        ApiResponse<DealershipImportResult> response = controller.importDealership(
                multipart(workbookBytes(List.of(row1, row2))));

        assertThat(response.getCode()).isEqualTo("000000");
        DealershipImportResult result = response.getData();
        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getSuccessCount()).isEqualTo(2);
        assertThat(result.getFailedCount()).isZero();
        assertThat(result.getErrors()).isEmpty();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DealershipPo>> captor = ArgumentCaptor.forClass(List.class);
        verify(mapper).batchInsertPo(captor.capture());
        verify(mapper, never()).updatePo(any());
        verify(mapper, never()).insertPo(any());
        List<DealershipPo> inserted = captor.getValue();
        assertThat(inserted).hasSize(2);
        DealershipPo first = inserted.get(0);
        assertThat(first.getCode()).isEqualTo("SHDE01");
        assertThat(first.getId()).isNull();
        assertThat(first.getCreateTime()).isNull();
        assertThat(first.getStoreFormat()).isEqualTo((short) 2);
        assertThat(first.getEnable()).isTrue();
        assertThat(first.getServiceType()).isEqualTo("S,D");
        assertThat(first.getBusinessHours()).isEqualTo("09:00-18:00,22:00-02:00");
        DealershipPo second = inserted.get(1);
        assertThat(second.getServiceType()).isEqualTo("S,D,A");
        assertThat(second.getEnable()).isFalse();
        assertThat(second.getSort()).isEqualTo(7);
    }

    @Test
    @DisplayName("导入非法行：返回行级错误（含行号与 code），整批不落库")
    void importInvalidRowsAtomicFailure() throws Exception {
        when(mapper.countByCodeIncludingInvalid(any(), any())).thenReturn(0);
        Map<String, String> valid = validRow("A01");
        Map<String, String> missingName = validRow("B01");
        missingName.put("门店名称", "");
        Map<String, String> badHours = validRow("C01");
        badHours.put("营业时间", "9:00-18:00");
        Map<String, String> badService = validRow("D01");
        badService.put("服务类型", "X");

        ApiResponse<DealershipImportResult> response = controller.importDealership(
                multipart(workbookBytes(List.of(valid, missingName, badHours, badService))));

        assertThat(response.getCode()).isEqualTo("000000");
        DealershipImportResult result = response.getData();
        assertThat(result.getTotal()).isEqualTo(4);
        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getFailedCount()).isEqualTo(3);
        assertThat(result.getErrors()).extracting(DealershipImportResult.ImportError::getRow).containsExactly(3, 4, 5);
        assertThat(result.getErrors()).extracting(DealershipImportResult.ImportError::getCode)
                .containsExactly("B01", "C01", "D01");
        assertThat(result.getErrors().get(0).getMessage()).contains("门店名称不能为空");
        assertThat(result.getErrors().get(1).getMessage()).contains("营业时间格式");
        assertThat(result.getErrors().get(2).getMessage()).contains("服务类型");
        verify(mapper, never()).batchInsertPo(anyList());
    }

    @Test
    @DisplayName("导入：文件内重复 code 与数据库重复（含逻辑删除）均整批失败")
    void importRejectsDuplicateCodes() throws Exception {
        when(mapper.countByCodeIncludingInvalid(any(), any())).thenReturn(0);
        Map<String, String> r1 = validRow("DUP01");
        Map<String, String> r2 = validRow("DUP01");
        ApiResponse<DealershipImportResult> fileDup = controller.importDealership(
                multipart(workbookBytes(List.of(r1, r2))));
        assertThat(fileDup.getData().getTotal()).isEqualTo(2);
        assertThat(fileDup.getData().getFailedCount()).isEqualTo(1);
        assertThat(fileDup.getData().getErrors().get(0).getRow()).isEqualTo(3);
        assertThat(fileDup.getData().getErrors().get(0).getMessage()).contains("文件内门店代码重复");
        verify(mapper, never()).batchInsertPo(anyList());

        when(mapper.countByCodeIncludingInvalid("DBDUP", null)).thenReturn(1);
        ApiResponse<DealershipImportResult> dbDup = controller.importDealership(
                multipart(workbookBytes(List.of(validRow("DBDUP")))));
        assertThat(dbDup.getData().getFailedCount()).isEqualTo(1);
        assertThat(dbDup.getData().getErrors().get(0).getRow()).isEqualTo(2);
        assertThat(dbDup.getData().getErrors().get(0).getMessage()).contains("门店代码已存在（含已删除门店）");
        verify(mapper, never()).batchInsertPo(anyList());
    }

    @Test
    @DisplayName("导入解析错误按行返回（如经营类型非数字）")
    void importParseErrorPerRow() throws Exception {
        Map<String, String> row = validRow("PARSE01");
        row.put("经营类型", "abc");
        ApiResponse<DealershipImportResult> response = controller.importDealership(
                multipart(workbookBytes(List.of(row))));
        assertThat(response.getCode()).isEqualTo("000000");
        assertThat(response.getData().getFailedCount()).isEqualTo(1);
        assertThat(response.getData().getErrors().get(0).getRow()).isEqualTo(2);
        assertThat(response.getData().getErrors().get(0).getCode()).isEqualTo("PARSE01");
        assertThat(response.getData().getErrors().get(0).getMessage()).contains("经营类型格式不正确");
        verify(mapper, never()).batchInsertPo(anyList());
    }

    @Test
    @DisplayName("导入拒绝：空文件、非 xlsx、仅表头无数据、超 1000 行")
    void importFileLevelRejections() throws Exception {
        ApiResponse<DealershipImportResult> empty = controller.importDealership(
                new MockMultipartFile("file", "stores.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        new byte[0]));
        assertThat(empty.getCode()).isEqualTo("100001");
        assertThat(empty.getMessage()).contains("不能为空");

        ApiResponse<DealershipImportResult> wrongExt = controller.importDealership(
                new MockMultipartFile("file", "stores.xls", "application/vnd.ms-excel", workbookBytes(List.of())));
        assertThat(wrongExt.getCode()).isEqualTo("100001");
        assertThat(wrongExt.getMessage()).contains(".xlsx");

        ApiResponse<DealershipImportResult> headerOnly = controller.importDealership(
                multipart(workbookBytes(List.of())));
        assertThat(headerOnly.getCode()).isEqualTo("100001");
        assertThat(headerOnly.getMessage()).contains("无有效数据");

        List<Map<String, String>> tooMany = new ArrayList<>();
        for (int i = 0; i < 1001; i++) {
            Map<String, String> row = new LinkedHashMap<>();
            row.put("门店代码", "C" + i);
            tooMany.add(row);
        }
        ApiResponse<DealershipImportResult> overLimit = controller.importDealership(
                multipart(workbookBytes(tooMany)));
        assertThat(overLimit.getCode()).isEqualTo("100001");
        assertThat(overLimit.getMessage()).contains("1000");
        verify(mapper, never()).batchInsertPo(anyList());
    }

    @Test
    @DisplayName("批量插入异常兜底为参数错误且不返回成功")
    void importBatchInsertFailure() throws Exception {
        when(mapper.countByCodeIncludingInvalid("SHDE01", null)).thenReturn(0);
        when(mapper.batchInsertPo(anyList())).thenThrow(new org.springframework.dao.DuplicateKeyException("dup"));
        ApiResponse<DealershipImportResult> response = controller.importDealership(
                multipart(workbookBytes(List.of(validRow("SHDE01")))));
        assertThat(response.getCode()).isEqualTo("100001");
        assertThat(response.getMessage()).contains("门店代码已存在");
    }

    private MockMultipartFile multipart(byte[] bytes) {
        return new MockMultipartFile("file", "stores.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
    }

    private Map<String, String> validRow(String code) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put("门店代码", code);
        row.put("门店名称", code + "门店");
        row.put("大区代码", "R1");
        row.put("小区代码", "A1");
        row.put("组织代码", "ORG1");
        row.put("服务类型", "S,D");
        row.put("门店状态", "1");
        return row;
    }

    private byte[] workbookBytes(List<Map<String, String>> rows) throws Exception {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("门店信息");
            Row header = sheet.createRow(0);
            CellStyle style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat("@"));
            for (int i = 0; i < HEADERS.size(); i++) {
                header.createCell(i).setCellValue(HEADERS.get(i));
            }
            for (int r = 0; r < rows.size(); r++) {
                Row data = sheet.createRow(r + 1);
                Map<String, String> values = rows.get(r);
                for (int i = 0; i < HEADERS.size(); i++) {
                    String value = values.get(HEADERS.get(i));
                    if (value != null) {
                        Cell cell = data.createCell(i);
                        cell.setCellStyle(style);
                        cell.setCellValue(value);
                    }
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private List<String> headers(Sheet sheet) {
        List<String> headers = new ArrayList<>();
        Row header = sheet.getRow(0);
        header.forEach(c -> headers.add(c.getStringCellValue()));
        return headers;
    }

    private String cell(Row row, int index) {
        Cell cell = row.getCell(index);
        if (cell == null) {
            return null;
        }
        return cell.getStringCellValue();
    }

    private DataValidation validationAt(List<? extends DataValidation> validations, int column) {
        return validations.stream()
                .filter(v -> v.getRegions() != null
                        && v.getRegions().getCellRangeAddresses().length > 0
                        && v.getRegions().getCellRangeAddress(0).getFirstColumn() == column)
                .findFirst().orElse(null);
    }

    private DealershipPo fullPo() {
        DealershipPo po = DealershipPo.builder()
                .id(1L).code("SHDE01").name("上海交付门店").shortName("沪交付").engName("Shanghai")
                .formerName("曾用名").storeFormat((short) 1).serviceType("S,D")
                .registeredCapital(new BigDecimal("1000.00")).showroomArea("500").groundArea("2000")
                .businessScope("整车销售").businessHours("09:00-18:00,22:00-02:00")
                .address("上海市浦东新区").lon("121.473962").lat("31.234567")
                .regionCode("R1").areaCode("A1").orgCode("ORG1")
                .provinceCode("310000").cityCode("310100").countyCode("310105")
                .fax("021-1").tel("021-2").mobile("13800000000").zipcode("200000").email("sh@example.com")
                .serviceTel("400-1").legalPerson("张三").manager("李四")
                .state("5").enable(true).sort(3).description("备注")
                .createTime(new Date(1794575931000L)).modifyTime(new Date(1794575931000L))
                .rowValid(true).build();
        return po;
    }
}
