package net.hwyz.iov.cloud.edd.org.service.adapter.web.controller.mpt;

import cn.hutool.core.util.StrUtil;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipImportResult;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipMpt;
import net.hwyz.iov.cloud.edd.org.api.vo.OrgMpt;
import net.hwyz.iov.cloud.edd.org.api.vo.RegionOption;
import net.hwyz.iov.cloud.edd.org.service.adapter.web.assembler.DealershipMptAssembler;
import net.hwyz.iov.cloud.edd.org.service.adapter.web.support.DealershipExcelImportSupport;
import net.hwyz.iov.cloud.edd.org.service.adapter.web.support.DealershipExcelImportSupport.ImportRow;
import net.hwyz.iov.cloud.edd.org.service.application.dto.query.OrganizationQuery;
import net.hwyz.iov.cloud.edd.org.service.application.dto.result.OrganizationTreeDto;
import net.hwyz.iov.cloud.edd.org.service.application.service.DealershipAppService;
import net.hwyz.iov.cloud.edd.org.service.application.service.OrgAppService;
import net.hwyz.iov.cloud.edd.org.service.domain.exception.BusinessException;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;
import net.hwyz.iov.cloud.framework.audit.annotation.Log;
import net.hwyz.iov.cloud.framework.audit.enums.BusinessType;
import net.hwyz.iov.cloud.framework.common.bean.ApiResponse;
import net.hwyz.iov.cloud.framework.common.bean.PageResult;
import net.hwyz.iov.cloud.framework.common.exception.CommonErrorCode;
import net.hwyz.iov.cloud.framework.common.util.ExcelUtil;
import net.hwyz.iov.cloud.framework.security.annotation.RequiresPermissions;
import net.hwyz.iov.cloud.framework.security.util.SecurityUtils;
import net.hwyz.iov.cloud.framework.web.controller.BaseController;
import net.hwyz.iov.cloud.framework.web.domain.TreeSelect;
import net.hwyz.iov.cloud.framework.web.util.PageUtil;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 门店相关管理接口实现类
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/api/mpt/dealership/v1")
public class MptDealershipController extends BaseController {

    private static final int MAX_IMPORT_ROWS = 1000;
    private static final long MAX_IMPORT_SIZE = 10L * 1024 * 1024;

    private final OrgAppService orgAppService;
    private final DealershipAppService dealershipAppService;

    /**
     * 分页查询门店信息
     *
     * @param dealership 门店信息
     * @return 门店信息列表
     */
    @RequiresPermissions("org:dealership:info:list")
    @GetMapping(value = "/list")
    public ApiResponse<PageResult<DealershipMpt>> list(DealershipMpt dealership) {
        log.info("管理后台用户[{}]分页查询门店信息", SecurityUtils.getUsername());
        try {
            DealershipAppService.validateListFilterValues(dealership.getServiceType(), dealership.getState());
        } catch (BusinessException e) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, e.getMessage());
        }
        startPage();
        List<DealershipPo> dealershipPoList = searchDealerships(dealership);
        return ApiResponse.ok(getPageResult(PageUtil.convert(dealershipPoList, DealershipMptAssembler.INSTANCE::fromPo)));
    }

    /**
     * 导出门店信息
     *
     * @param response   响应
     * @param dealership 门店信息
     */
    @Log(title = "门店管理", businessType = BusinessType.EXPORT)
    @RequiresPermissions("org:dealership:info:export")
    @PostMapping("/export")
    public void export(HttpServletResponse response, DealershipMpt dealership) {
        log.info("管理后台用户[{}]导出门店信息", SecurityUtils.getUsername());
        // 与列表同口径校验，非法筛选值拒绝导出，避免退化为全量导出
        DealershipAppService.validateListFilterValues(dealership.getServiceType(), dealership.getState());
        List<DealershipPo> dealershipPoList = searchDealerships(dealership);
        List<DealershipMpt> dealershipMptList = PageUtil.convert(dealershipPoList,
                DealershipMptAssembler.INSTANCE::fromPo);
        new ExcelUtil<>(DealershipMpt.class).exportExcel(response, dealershipMptList, "门店信息");
    }

    /**
     * 下载门店导入模板（EDD-ORG-DSN-CR-005）
     *
     * @param response 响应
     */
    @Log(title = "门店管理", businessType = BusinessType.EXPORT)
    @RequiresPermissions("org:dealership:info:import")
    @PostMapping("/importTemplate")
    public void importTemplate(HttpServletResponse response) {
        log.info("管理后台用户[{}]下载门店导入模板", SecurityUtils.getUsername());
        String fileName = URLEncoder.encode("门店信息导入模板.xlsx", StandardCharsets.UTF_8);
        response.setHeader("Content-Disposition", "attachment;filename=" + fileName);
        new ExcelUtil<>(DealershipMpt.class).importTemplateExcel(response, "门店信息");
    }

    /**
     * 导入门店信息（仅新增，最大1000行，整批校验通过后单事务落库，EDD-ORG-DSN-CR-005）
     *
     * @param file 导入文件（.xlsx）
     * @return 导入结果
     */
    @Log(title = "门店管理", businessType = BusinessType.IMPORT)
    @RequiresPermissions("org:dealership:info:import")
    @PostMapping("/import")
    public ApiResponse<DealershipImportResult> importDealership(@RequestParam("file") MultipartFile file) {
        log.info("管理后台用户[{}]导入门店信息", SecurityUtils.getUsername());
        if (file == null || file.isEmpty()) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "导入文件不能为空");
        }
        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || !originalFilename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "仅支持 .xlsx 格式的 Excel 文件");
        }
        if (file.getSize() > MAX_IMPORT_SIZE) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "导入文件大小不能超过10MB");
        }
        List<ImportRow> importRows;
        try {
            importRows = DealershipExcelImportSupport.parse(file.getInputStream(), DealershipMpt.class);
        } catch (BusinessException e) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, e.getMessage());
        } catch (Exception e) {
            log.warn("门店导入文件解析失败: {}", e.getMessage());
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "导入文件解析失败：" + e.getMessage());
        }
        if (importRows.isEmpty()) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "导入文件无有效数据");
        }
        if (importRows.size() > MAX_IMPORT_ROWS) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "单次导入最多支持1000行数据");
        }

        List<DealershipImportResult.ImportError> errors = new ArrayList<>();
        List<DealershipPo> validList = new ArrayList<>();
        Map<String, Integer> firstRowByCode = new HashMap<>();
        String userId = currentUserId();
        for (ImportRow row : importRows) {
            int rowNumber = row.getRowNumber();
            String rawCode = row.getCode();
            if (row.getError() != null) {
                errors.add(importError(rowNumber, rawCode, row.getError()));
                continue;
            }
            DealershipPo po = DealershipMptAssembler.INSTANCE.toPo(row.getData());
            po.setId(null);
            po.setCreateTime(null);
            po.setCreateBy(userId);
            po.setModifyBy(userId);
            try {
                dealershipAppService.normalizeAndValidate(po);
            } catch (BusinessException e) {
                errors.add(importError(rowNumber, rawCode, e.getMessage()));
                continue;
            }
            String normalizedCode = po.getCode();
            Integer firstRow = firstRowByCode.get(normalizedCode);
            if (firstRow != null) {
                errors.add(importError(rowNumber, normalizedCode,
                        "文件内门店代码重复（首次出现第" + firstRow + "行）"));
                continue;
            }
            if (!dealershipAppService.checkCodeUnique(null, normalizedCode)) {
                errors.add(importError(rowNumber, normalizedCode, "门店代码已存在（含已删除门店）"));
                continue;
            }
            firstRowByCode.put(normalizedCode, rowNumber);
            validList.add(po);
        }
        if (!errors.isEmpty()) {
            return ApiResponse.ok(DealershipImportResult.builder()
                    .total(importRows.size())
                    .successCount(0)
                    .failedCount(errors.size())
                    .errors(errors)
                    .build());
        }
        try {
            dealershipAppService.batchCreateDealerships(validList);
        } catch (BusinessException e) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, e.getMessage());
        }
        return ApiResponse.ok(DealershipImportResult.builder()
                .total(importRows.size())
                .successCount(importRows.size())
                .failedCount(0)
                .errors(new ArrayList<>())
                .build());
    }

    /**
     * 获取行政区划选项（EDD-ORG-DSN-CR-005）
     *
     * @param level      层级：PROVINCE/CITY/COUNTY（必填）
     * @param parentCode 父级代码
     * @param keyword    关键字
     * @param limit      返回上限（默认20，上限50）
     * @return 行政区划选项
     */
    @RequiresPermissions("org:dealership:info:list")
    @GetMapping("/regionOptions")
    public ApiResponse<List<RegionOption>> regionOptions(@RequestParam(required = false) String level,
                                                         @RequestParam(required = false) String parentCode,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) Integer limit) {
        log.info("管理后台用户[{}]获取行政区划选项，level[{}]，parentCode[{}]，keyword[{}]，limit[{}]",
                SecurityUtils.getUsername(), level, parentCode, keyword, limit);
        String normalizedLevel = level == null ? null : level.trim();
        if (!"PROVINCE".equals(normalizedLevel) && !"CITY".equals(normalizedLevel)
                && !"COUNTY".equals(normalizedLevel)) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM,
                    "行政区划级别参数非法，仅支持 PROVINCE/CITY/COUNTY");
        }
        try {
            return ApiResponse.ok(dealershipAppService.getRegionOptions(normalizedLevel, parentCode, keyword, limit));
        } catch (BusinessException e) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, e.getMessage());
        }
    }

    /**
     * 根据门店ID获取门店信息
     *
     * @param dealershipId 门店ID
     * @return 门店信息
     */
    @RequiresPermissions("org:dealership:info:query")
    @GetMapping(value = "/{dealershipId}")
    public ApiResponse<DealershipMpt> getInfo(@PathVariable Long dealershipId) {
        log.info("管理后台用户[{}]根据门店ID[{}]获取门店信息", SecurityUtils.getUsername(), dealershipId);
        DealershipPo dealershipPo = dealershipAppService.getDealershipById(dealershipId);
        return ApiResponse.ok(DealershipMptAssembler.INSTANCE.fromPo(dealershipPo));
    }

    /**
     * 新增门店信息
     *
     * @param dealership 门店信息
     * @return 结果
     */
    @Log(title = "门店管理", businessType = BusinessType.INSERT)
    @RequiresPermissions("org:dealership:info:add")
    @PostMapping
    public ApiResponse<Integer> add(@Validated @RequestBody DealershipMpt dealership) {
        log.info("管理后台用户[{}]新增门店信息[{}]", SecurityUtils.getUsername(), dealership.getCode());
        if (StrUtil.isNotBlank(dealership.getCode())
                && !dealershipAppService.checkCodeUnique(null, dealership.getCode())) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM,
                    "新增门店'" + dealership.getCode() + "'失败，门店代码已存在（含已删除门店）");
        }
        DealershipPo dealershipPo = DealershipMptAssembler.INSTANCE.toPo(dealership);
        String userId = currentUserId();
        dealershipPo.setCreateBy(userId);
        dealershipPo.setModifyBy(userId);
        try {
            return ApiResponse.ok(dealershipAppService.createDealership(dealershipPo));
        } catch (BusinessException e) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, e.getMessage());
        }
    }

    /**
     * 修改保存门店信息
     *
     * @param dealership 门店信息
     * @return 结果
     */
    @Log(title = "门店管理", businessType = BusinessType.UPDATE)
    @RequiresPermissions("org:dealership:info:edit")
    @PutMapping
    public ApiResponse<Integer> edit(@Validated @RequestBody DealershipMpt dealership) {
        log.info("管理后台用户[{}]修改保存门店信息[{}]", SecurityUtils.getUsername(), dealership.getCode());
        if (dealership.getId() == null) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "门店ID不能为空");
        }
        DealershipPo existing = dealershipAppService.getDealershipById(dealership.getId());
        if (existing == null) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "门店不存在或已删除");
        }
        if (StrUtil.isBlank(dealership.getCode())) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "门店代码不能为空");
        }
        String requestCode = dealership.getCode().trim();
        if (!requestCode.equals(existing.getCode())) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, "门店代码不可修改");
        }
        if (!dealershipAppService.checkCodeUnique(dealership.getId(), requestCode)) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM,
                    "修改保存门店'" + requestCode + "'失败，门店代码已存在（含已删除门店）");
        }
        DealershipPo dealershipPo = DealershipMptAssembler.INSTANCE.toPo(dealership);
        dealershipPo.setModifyBy(currentUserId());
        try {
            return ApiResponse.ok(dealershipAppService.modifyDealership(dealershipPo));
        } catch (BusinessException e) {
            return ApiResponse.fail(CommonErrorCode.INVALID_PARAM, e.getMessage());
        }
    }

    /**
     * 删除门店信息（批量逻辑删除）
     *
     * @param dealershipIds 门店ID数组
     * @return 结果
     */
    @Log(title = "门店管理", businessType = BusinessType.DELETE)
    @RequiresPermissions("org:dealership:info:remove")
    @DeleteMapping("/{dealershipIds}")
    public ApiResponse<Integer> remove(@PathVariable Long[] dealershipIds) {
        log.info("管理后台用户[{}]删除门店信息[{}]", SecurityUtils.getUsername(), dealershipIds);
        return ApiResponse.ok(dealershipAppService.deleteDealershipByIds(dealershipIds));
    }

    /**
     * 获取组织树结构
     *
     * @param org 组织架构
     * @return 组织树结构
     */
    @RequiresPermissions("org:dealership:info:list")
    @GetMapping(value = "/orgTree")
    public ApiResponse<List<TreeSelect>> orgTree(OrgMpt org) {
        log.info("管理后台用户[{}]获取组织树结构", SecurityUtils.getUsername());
        OrganizationQuery query = OrganizationQuery.builder()
                .code(org.getCode())
                .name(org.getName())
                .orgType(org.getOrgType())
                .build();
        List<OrganizationTreeDto> treeDtos = orgAppService.getOrganizationTree(query);
        return ApiResponse.ok(convertToTreeSelect(treeDtos));
    }

    private List<DealershipPo> searchDealerships(DealershipMpt dealership) {
        return dealershipAppService.search(dealership.getCode(), dealership.getName(),
                dealership.getRegionCode(), dealership.getAreaCode(),
                dealership.getProvinceCode(), dealership.getCityCode(), dealership.getCountyCode(),
                dealership.getOrgCode(), dealership.getServiceType(), dealership.getState(),
                dealership.getEnable(), getBeginTime(dealership), getEndTime(dealership));
    }

    private DealershipImportResult.ImportError importError(int rowNumber, String code, String message) {
        return DealershipImportResult.ImportError.builder()
                .row(rowNumber)
                .code(code)
                .message(message)
                .build();
    }

    private String currentUserId() {
        Long userId = SecurityUtils.getUserId();
        return userId == null ? null : userId.toString();
    }

    private List<TreeSelect> convertToTreeSelect(List<OrganizationTreeDto> treeDtos) {
        List<TreeSelect> treeSelects = new ArrayList<>();
        for (OrganizationTreeDto dto : treeDtos) {
            TreeSelect treeSelect = new TreeSelect();
            treeSelect.setId(dto.getCode());
            treeSelect.setLabel(dto.getName());
            treeSelect.setType(dto.getOrgType());
            treeSelect.setChildren(dto.getChildren() != null ? convertToTreeSelect(dto.getChildren()) : new ArrayList<>());
            treeSelects.add(treeSelect);
        }
        return treeSelects;
    }
}
