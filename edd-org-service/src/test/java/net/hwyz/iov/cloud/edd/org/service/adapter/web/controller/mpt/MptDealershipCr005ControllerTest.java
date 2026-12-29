package net.hwyz.iov.cloud.edd.org.service.adapter.web.controller.mpt;

import net.hwyz.iov.cloud.edd.org.api.vo.DealershipMpt;
import net.hwyz.iov.cloud.edd.org.api.vo.RegionOption;
import net.hwyz.iov.cloud.edd.org.service.application.service.DealershipAppService;
import net.hwyz.iov.cloud.edd.org.service.application.service.OrgAppService;
import net.hwyz.iov.cloud.edd.org.service.domain.exception.BusinessException;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;
import net.hwyz.iov.cloud.framework.common.bean.ApiResponse;
import net.hwyz.iov.cloud.framework.common.bean.PageResult;
import net.hwyz.iov.cloud.framework.security.annotation.RequiresPermissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Method;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * EDD-ORG-DSN-CR-005：MptDealershipController 权限注解、筛选校验、新增/修改/删除/区划选项行为测试。
 */
class MptDealershipCr005ControllerTest {

    private OrgAppService orgAppService;
    private DealershipAppService dealershipAppService;
    private MptDealershipController controller;

    @BeforeEach
    void setUp() {
        orgAppService = mock(OrgAppService.class);
        dealershipAppService = mock(DealershipAppService.class);
        controller = new MptDealershipController(orgAppService, dealershipAppService);
    }

    @Test
    @DisplayName("权限注解绑定既有权限项（不新增权限码）")
    void permissionAnnotations() throws Exception {
        assertPermission("list", "org:dealership:info:list", DealershipMpt.class);
        assertPermission("getInfo", "org:dealership:info:query", Long.class);
        assertPermission("add", "org:dealership:info:add", DealershipMpt.class);
        assertPermission("edit", "org:dealership:info:edit", DealershipMpt.class);
        assertPermission("remove", "org:dealership:info:remove", Long[].class);
        assertPermission("export", "org:dealership:info:export", jakarta.servlet.http.HttpServletResponse.class, DealershipMpt.class);
        assertPermission("importTemplate", "org:dealership:info:import", jakarta.servlet.http.HttpServletResponse.class);
        assertPermission("importDealership", "org:dealership:info:import", org.springframework.web.multipart.MultipartFile.class);
        assertPermission("regionOptions", "org:dealership:info:list", String.class, String.class, String.class, Integer.class);
        assertPermission("orgTree", "org:dealership:info:list", net.hwyz.iov.cloud.edd.org.api.vo.OrgMpt.class);
    }

    @Test
    @DisplayName("列表：非法 serviceType/state 返回可理解错误且不查询")
    void listRejectsInvalidFilters() {
        ApiResponse<PageResult<DealershipMpt>> response = controller.list(DealershipMpt.builder().serviceType("X").build());
        assertThat(response.getCode()).isEqualTo("100001");
        assertThat(response.getMessage()).contains("服务类型筛选值非法");
        org.mockito.Mockito.verifyNoInteractions(dealershipAppService);

        ApiResponse<PageResult<DealershipMpt>> stateResponse =
                controller.list(DealershipMpt.builder().state("9").build());
        assertThat(stateResponse.getCode()).isEqualTo("100001");
        assertThat(stateResponse.getMessage()).contains("门店状态筛选值非法");
        org.mockito.Mockito.verifyNoInteractions(dealershipAppService);
    }

    @Test
    @DisplayName("列表：扩展筛选参数完整透传并返回完整字段")
    void listPassesAllFiltersAndReturnsFields() {
        DealershipMpt query = DealershipMpt.builder()
                .code("SHDE01").name("上海").regionCode("R1").areaCode("A1")
                .provinceCode("310000").cityCode("310100").countyCode("310105").orgCode("ORG1")
                .serviceType("S").state("1").enable(true).build();
        query.getParams().put("beginTime", "2026-01-01");
        query.getParams().put("endTime", "2026-12-31");
        DealershipPo po = DealershipPo.builder()
                .id(1L).code("SHDE01").name("上海交付门店").shortName("沪交付").storeFormat((short) 1)
                .serviceType("S,D").registeredCapital(new java.math.BigDecimal("100.00"))
                .businessHours("09:00-18:00").provinceCode("310000").cityCode("310100").countyCode("310105")
                .state("1").enable(true).sort(2).description("备注").rowValid(true).build();
        when(dealershipAppService.search(eq("SHDE01"), eq("上海"), eq("R1"), eq("A1"),
                eq("310000"), eq("310100"), eq("310105"), eq("ORG1"), eq("S"), eq("1"), eq(Boolean.TRUE),
                any(Date.class), any(Date.class))).thenReturn(List.of(po));

        org.springframework.mock.web.MockHttpServletRequest httpRequest =
                new org.springframework.mock.web.MockHttpServletRequest();
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(httpRequest));
        ApiResponse<PageResult<DealershipMpt>> response;
        try {
            response = controller.list(query);
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
            net.hwyz.iov.cloud.framework.web.util.PageUtil.clearPage();
        }
        assertThat(response.getCode()).isEqualTo("000000");
        assertThat(response.getData().getItems()).hasSize(1);
        DealershipMpt item = response.getData().getItems().get(0);
        assertThat(item.getShortName()).isEqualTo("沪交付");
        assertThat(item.getStoreFormat()).isEqualTo((short) 1);
        assertThat(item.getState()).isEqualTo("1");
        assertThat(item.getEnable()).isTrue();
        assertThat(item.getDescription()).isEqualTo("备注");
    }

    @Test
    @DisplayName("新增：重复 code（含已删除门店）拒绝且不落库")
    void addRejectsDuplicate() {
        when(dealershipAppService.checkCodeUnique(null, "SHDE01")).thenReturn(false);
        ApiResponse<Integer> response = controller.add(DealershipMpt.builder().code("SHDE01").build());
        assertThat(response.getCode()).isEqualTo("100001");
        assertThat(response.getMessage()).contains("门店代码已存在（含已删除门店）");
        verify(dealershipAppService, never()).createDealership(any());
    }

    @Test
    @DisplayName("新增：校验通过委托服务并返回行数")
    void addDelegatesToService() {
        when(dealershipAppService.checkCodeUnique(null, "SHDE01")).thenReturn(true);
        when(dealershipAppService.createDealership(any())).thenReturn(1);
        ApiResponse<Integer> response = controller.add(DealershipMpt.builder().code("SHDE01").build());
        assertThat(response.getCode()).isEqualTo("000000");
        assertThat(response.getData()).isEqualTo(1);
        ArgumentCaptor<DealershipPo> captor = ArgumentCaptor.forClass(DealershipPo.class);
        verify(dealershipAppService).createDealership(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("SHDE01");
    }

    @Test
    @DisplayName("修改：code 与库内不同拒绝并提示「门店代码不可修改」，不做更新")
    void editRejectsCodeChange() {
        when(dealershipAppService.getDealershipById(1L))
                .thenReturn(DealershipPo.builder().id(1L).code("SHDE01").rowValid(true).build());
        DealershipMpt request = DealershipMpt.builder().id(1L).code("CHANGED").build();
        ApiResponse<Integer> response = controller.edit(request);
        assertThat(response.getCode()).isEqualTo("100001");
        assertThat(response.getMessage()).contains("门店代码不可修改");
        verify(dealershipAppService, never()).modifyDealership(any());
    }

    @Test
    @DisplayName("修改：仍做唯一校验排除自身，重复拒绝；正常时委托服务")
    void editChecksUniqueAndDelegates() {
        when(dealershipAppService.getDealershipById(1L))
                .thenReturn(DealershipPo.builder().id(1L).code("SHDE01").rowValid(true).build());
        when(dealershipAppService.checkCodeUnique(1L, "SHDE01")).thenReturn(false);
        ApiResponse<Integer> dup = controller.edit(DealershipMpt.builder().id(1L).code("SHDE01").build());
        assertThat(dup.getMessage()).contains("门店代码已存在（含已删除门店）");
        verify(dealershipAppService, never()).modifyDealership(any());

        when(dealershipAppService.checkCodeUnique(1L, "SHDE01")).thenReturn(true);
        when(dealershipAppService.modifyDealership(any())).thenReturn(1);
        ApiResponse<Integer> ok = controller.edit(DealershipMpt.builder().id(1L).code("SHDE01").build());
        assertThat(ok.getData()).isEqualTo(1);
        verify(dealershipAppService).modifyDealership(any());
    }

    @Test
    @DisplayName("修改：记录不存在或ID缺失拒绝")
    void editRejectsMissingRecord() {
        assertThat(controller.edit(DealershipMpt.builder().code("SHDE01").build()).getMessage())
                .contains("门店ID不能为空");
        when(dealershipAppService.getDealershipById(9L)).thenReturn(null);
        assertThat(controller.edit(DealershipMpt.builder().id(9L).code("SHDE01").build()).getMessage())
                .contains("门店不存在或已删除");
    }

    @Test
    @DisplayName("删除：委托批量逻辑删除服务")
    void removeDelegatesLogicalDelete() {
        Long[] ids = {1L, 2L};
        when(dealershipAppService.deleteDealershipByIds(ids)).thenReturn(2);
        ApiResponse<Integer> response = controller.remove(ids);
        assertThat(response.getData()).isEqualTo(2);
        verify(dealershipAppService).deleteDealershipByIds(ids);
    }

    @Test
    @DisplayName("详情：返回全部业务字段；逻辑删除/不存在返回 null")
    void getInfoReturnsFullFieldsAndNullForDeleted() {
        DealershipPo po = DealershipPo.builder()
                .id(1L).code("SHDE01").name("门店").shortName("简称").engName("Eng").formerName("曾用")
                .storeFormat((short) 2).serviceType("A").registeredCapital(new java.math.BigDecimal("10.50"))
                .showroomArea("100").groundArea("200").businessScope("范围").businessHours("09:00-18:00")
                .address("地址").lon("121.1").lat("31.2").regionCode("R1").areaCode("A1").orgCode("ORG1")
                .provinceCode("310000").cityCode("310100").countyCode("310105").fax("f").tel("t").mobile("m")
                .zipcode("200000").email("a@b.com").serviceTel("s").legalPerson("法").manager("经")
                .state("0").enable(false).sort(9).description("备注")
                .modifyTime(new Date(2000L)).rowValid(true).build();
        when(dealershipAppService.getDealershipById(1L)).thenReturn(po);
        DealershipMpt result = controller.getInfo(1L).getData();
        assertThat(result.getShortName()).isEqualTo("简称");
        assertThat(result.getModifyTime()).isEqualTo(new Date(2000L));
        assertThat(result.getStoreFormat()).isEqualTo((short) 2);
        assertThat(result.getRegisteredCapital()).isEqualByComparingTo("10.50");
        assertThat(result.getState()).isEqualTo("0");
        assertThat(result.getEnable()).isFalse();
        assertThat(result.getDescription()).isEqualTo("备注");

        when(dealershipAppService.getDealershipById(2L)).thenReturn(null);
        assertThat(controller.getInfo(2L).getData()).isNull();
    }

    @Test
    @DisplayName("regionOptions：非法 level 返回参数错误；合法委托服务返回列表")
    void regionOptionsBehavior() {
        ApiResponse<List<RegionOption>> invalid = controller.regionOptions("BAD", null, null, null);
        assertThat(invalid.getCode()).isEqualTo("100001");
        assertThat(invalid.getMessage()).contains("PROVINCE/CITY/COUNTY");
        verify(dealershipAppService, never()).getRegionOptions("BAD", null, null, null);

        RegionOption option = RegionOption.builder().code("440300").name("深圳市").fullName("广东省深圳市")
                .level("CITY").provinceCode("440000").provinceName("广东省").cityCode("440300").cityName("深圳市").build();
        when(dealershipAppService.getRegionOptions("CITY", "440000", "深", 20)).thenReturn(List.of(option));
        ApiResponse<List<RegionOption>> ok = controller.regionOptions("CITY", "440000", "深", 20);
        assertThat(ok.getCode()).isEqualTo("000000");
        assertThat(ok.getData()).containsExactly(option);
    }

    private void assertPermission(String methodName, String permission, Class<?>... paramTypes) throws Exception {
        Method method = MptDealershipController.class.getMethod(methodName, paramTypes);
        RequiresPermissions annotation = method.getAnnotation(RequiresPermissions.class);
        assertThat(annotation).as(methodName + " 缺少 @RequiresPermissions").isNotNull();
        assertThat(annotation.value()).containsExactly(permission);
    }
}
