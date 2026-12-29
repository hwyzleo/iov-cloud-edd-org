package net.hwyz.iov.cloud.edd.org.service;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import net.hwyz.iov.cloud.edd.org.api.fallback.OrgDealershipServiceFallbackFactory;
import net.hwyz.iov.cloud.edd.org.api.service.OrgDealershipService;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipImportResult;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipMpt;
import net.hwyz.iov.cloud.edd.org.api.vo.RegionOption;
import net.hwyz.iov.cloud.edd.org.service.adapter.web.controller.service.ServiceDealershipController;
import net.hwyz.iov.cloud.edd.org.service.application.service.DealershipAppService;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;
import net.hwyz.iov.cloud.framework.common.annotation.Excel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * EDD-ORG-DSN-CR-005：对外/管理后台契约、Feign/fallback 与内部 batch 接口测试。
 */
class DealershipContractCr005Test {

    private static final List<String> EXCEL_HEADERS = List.of(
            "门店代码", "门店名称", "简称", "英文名称", "曾用名称", "经营类型", "服务类型", "注册资金",
            "展厅面积", "占地面积", "经营范围", "营业时间", "门店地址", "经度", "纬度",
            "大区代码", "小区代码", "组织代码", "省级行政区代码", "地区级行政区代码", "县级行政区代码",
            "传真", "电话", "手机", "邮编", "电子邮箱", "服务电话", "法人", "店长",
            "门店状态", "是否启用", "排序", "备注", "创建时间");

    @Test
    @DisplayName("DealershipExService 扩展全部基础资料字段，既有字段类型不变且不含审计/rowValid")
    void exServiceContract() throws Exception {
        Set<String> fields = declaredFieldNames(DealershipExService.class);
        assertThat(fields).containsExactlyInAnyOrder(
                "id", "code", "name", "shortName", "engName", "formerName", "storeFormat", "serviceType",
                "registeredCapital", "showroomArea", "groundArea", "businessScope", "businessHours",
                "address", "lon", "lat", "regionCode", "areaCode", "orgCode", "provinceCode", "cityCode",
                "countyCode", "fax", "tel", "mobile", "zipcode", "email", "serviceTel", "legalPerson",
                "manager", "state", "enable", "sort", "description", "createTime", "modifyTime");
        assertThat(fields).doesNotContain("createBy", "modifyBy", "rowVersion", "rowValid");
        assertThat(DealershipExService.class.getDeclaredField("id").getType()).isEqualTo(Long.class);
        assertThat(DealershipExService.class.getDeclaredField("code").getType()).isEqualTo(String.class);
        assertThat(DealershipExService.class.getDeclaredField("sort").getType()).isEqualTo(Integer.class);
        assertThat(DealershipExService.class.getDeclaredField("createTime").getType()).isEqualTo(Date.class);
        assertThat(DealershipExService.class.getDeclaredField("storeFormat").getType()).isEqualTo(Short.class);
        assertThat(DealershipExService.class.getDeclaredField("registeredCapital").getType()).isEqualTo(BigDecimal.class);
        assertThat(DealershipExService.class.getDeclaredField("enable").getType()).isEqualTo(Boolean.class);
    }

    @Test
    @DisplayName("DealershipMpt 全部本期业务字段标注 @Excel：共34列且顺序与契约一致，id/审计列不导出")
    void mptExcelColumnContract() throws Exception {
        List<Field> excelFields = Arrays.stream(DealershipMpt.class.getDeclaredFields())
                .filter(f -> f.isAnnotationPresent(Excel.class))
                .sorted(Comparator.comparingInt(f -> f.getAnnotation(Excel.class).sort()))
                .collect(Collectors.toList());
        assertThat(excelFields).hasSize(34);
        assertThat(excelFields.stream().map(f -> f.getAnnotation(Excel.class).name()).collect(Collectors.toList()))
                .containsExactlyElementsOf(EXCEL_HEADERS);
        assertThat(DealershipMpt.class.getDeclaredField("id").isAnnotationPresent(Excel.class)).isFalse();
        java.lang.reflect.Field modifyTime = DealershipMpt.class.getDeclaredField("modifyTime");
        assertThat(modifyTime.getType()).isEqualTo(Date.class);
        assertThat(modifyTime.isAnnotationPresent(Excel.class)).isFalse();
    }

    @Test
    @DisplayName("DealershipMpt Bean Validation 注解与必填/格式约束存在")
    void mptValidationAnnotations() throws Exception {
        for (String required : List.of("code", "name", "orgCode", "regionCode", "areaCode", "serviceType", "state")) {
            Field field = DealershipMpt.class.getDeclaredField(required);
            assertThat(field.isAnnotationPresent(NotBlank.class)).as(required + " 缺少 @NotBlank").isTrue();
        }
        assertThat(DealershipMpt.class.getDeclaredField("code").isAnnotationPresent(Size.class)).isTrue();
        assertThat(DealershipMpt.class.getDeclaredField("registeredCapital").isAnnotationPresent(DecimalMin.class)).isTrue();
        assertThat(DealershipMpt.class.getDeclaredField("registeredCapital").isAnnotationPresent(Digits.class)).isTrue();
        assertThat(DealershipMpt.class.getDeclaredField("email").isAnnotationPresent(Email.class)).isTrue();
        assertThat(DealershipMpt.class.getDeclaredField("storeFormat").isAnnotationPresent(Min.class)).isTrue();
        assertThat(DealershipMpt.class.getDeclaredField("storeFormat").isAnnotationPresent(Max.class)).isTrue();
    }


    @Test
    @DisplayName("Bean Validation：可选字段空串可清空，必填缺失失败")
    void beanValidationOptionalBlankAndRequired() throws Exception {
        jakarta.validation.Validator validator = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();
        DealershipMpt mpt = DealershipMpt.builder()
                .code("SHDE01").name("门店").orgCode("ORG").regionCode("R").areaCode("A")
                .serviceType("S").state("1").email("").zipcode("").businessHours("").build();
        assertThat(validator.validate(mpt)).isEmpty();

        DealershipMpt missing = DealershipMpt.builder().code("SHDE01").name("门店").build();
        assertThat(validator.validate(missing)).isNotEmpty();
    }

    @Test
    @DisplayName("ImportResult/RegionOption VO 字段契约")
    void importResultAndRegionOptionFields() throws Exception {
        assertThat(declaredFieldNames(DealershipImportResult.class))
                .containsExactlyInAnyOrder("total", "successCount", "failedCount", "errors");
        assertThat(declaredFieldNames(DealershipImportResult.ImportError.class))
                .containsExactlyInAnyOrder("row", "code", "message");
        assertThat(declaredFieldNames(RegionOption.class))
                .containsExactlyInAnyOrder("code", "name", "fullName", "level", "provinceCode", "cityCode",
                        "provinceName", "cityName");
    }

    @Test
    @DisplayName("Feign 新增 getDealershipsByCodes：POST /batch、请求体 List<String>、返回 List<DealershipExService>")
    void feignBatchContract() throws Exception {
        Method method = OrgDealershipService.class.getDeclaredMethod("getDealershipsByCodes", List.class);
        PostMapping postMapping = method.getAnnotation(PostMapping.class);
        assertThat(postMapping).isNotNull();
        assertThat(postMapping.value()).containsExactly("/batch");
        assertThat(method.getParameters()[0].isAnnotationPresent(RequestBody.class)).isTrue();
        assertGenericReturnType(method, List.class, DealershipExService.class);
    }

    @Test
    @DisplayName("内部 batch 控制器路径与 Feign 契约一致，getByCode 映射扩展字段，不存在返回 null")
    void serviceControllerContract() {
        Method batch = ServiceDealershipController.class.getDeclaredMethods()[0];
        boolean found = false;
        for (Method m : ServiceDealershipController.class.getDeclaredMethods()) {
            if ("getDealershipsByCodes".equals(m.getName())) {
                found = true;
                PostMapping postMapping = m.getAnnotation(PostMapping.class);
                assertThat(postMapping).isNotNull();
                assertThat(postMapping.value()).containsExactly("/batch");
                assertThat(m.getParameters()[0].isAnnotationPresent(RequestBody.class)).isTrue();
            }
        }
        assertThat(found).isTrue();
        assertThat(batch).isNotNull();

        DealershipAppService appService = mock(DealershipAppService.class);
        ServiceDealershipController controller = new ServiceDealershipController(appService);
        DealershipPo po = fullPo();
        when(appService.getDealershipByCode("SHDE01")).thenReturn(po);
        DealershipExService byCode = controller.getByCode("SHDE01");
        assertThat(byCode.getCode()).isEqualTo("SHDE01");
        assertThat(byCode.getShortName()).isEqualTo("沪交付");
        assertThat(byCode.getStoreFormat()).isEqualTo((short) 1);
        assertThat(byCode.getBusinessHours()).isEqualTo("09:00-18:00,22:00-02:00");
        assertThat(byCode.getState()).isEqualTo("1");
        assertThat(byCode.getEnable()).isTrue();
        assertThat(byCode.getModifyTime()).isEqualTo(new Date(2000L));

        when(appService.getDealershipByCode("NONE")).thenReturn(null);
        assertThat(controller.getByCode("NONE")).isNull();

        when(appService.getDealershipsByCodes(List.of("SHDE01", "MISSING"))).thenReturn(List.of(po));
        List<DealershipExService> batchResult = controller.getDealershipsByCodes(List.of("SHDE01", "MISSING"));
        assertThat(batchResult).hasSize(1);
        assertThat(batchResult.get(0).getCode()).isEqualTo("SHDE01");
        assertThat(controller.getDealershipsByCodes(List.of())).isEmpty();
        verify(appService).getDealershipByCode("SHDE01");
    }

    @Test
    @DisplayName("Feign fallback：batch 返回 null 表示上游故障/结果未知")
    void fallbackBatchReturnsNull() {
        OrgDealershipService fallback = new OrgDealershipServiceFallbackFactory()
                .create(new IllegalStateException("ORG 不可用"));
        assertThatCode(() -> assertThat(fallback.getDealershipsByCodes(List.of("A", "B", "A"))).isNull())
                .doesNotThrowAnyException();
        assertThat(fallback.getDealershipsByCodes(null)).isNull();
        assertThat(fallback.getByCode("A")).isNull();
    }

    private DealershipPo fullPo() {
        return DealershipPo.builder()
                .id(1L)
                .code("SHDE01")
                .name("上海交付门店")
                .shortName("沪交付")
                .engName("Shanghai Delivery")
                .formerName("旧名称")
                .storeFormat((short) 1)
                .serviceType("S,D")
                .registeredCapital(new BigDecimal("1000.00"))
                .showroomArea("500")
                .groundArea("2000")
                .businessScope("整车销售")
                .businessHours("09:00-18:00,22:00-02:00")
                .address("上海市浦东新区")
                .lon("121.473962")
                .lat("31.234567")
                .regionCode("R1")
                .areaCode("A1")
                .orgCode("ORG1")
                .provinceCode("310000")
                .cityCode("310100")
                .countyCode("310105")
                .fax("021-1")
                .tel("021-2")
                .mobile("13800000000")
                .zipcode("200000")
                .email("sh@example.com")
                .serviceTel("400-1")
                .legalPerson("张三")
                .manager("李四")
                .state("1")
                .enable(true)
                .sort(3)
                .description("备注")
                .createTime(new Date(1000L))
                .modifyTime(new Date(2000L))
                .rowValid(true)
                .build();
    }

    @SuppressWarnings("unchecked")
    private void assertGenericReturnType(Method method, Class<?> raw, Class<?> generic) {
        Type type = method.getGenericReturnType();
        assertThat(type).isInstanceOf(ParameterizedType.class);
        ParameterizedType parameterizedType = (ParameterizedType) type;
        assertThat(parameterizedType.getRawType()).isEqualTo(raw);
        assertThat(parameterizedType.getActualTypeArguments()[0]).isEqualTo(generic);
    }

    private Set<String> declaredFieldNames(Class<?> type) {
        return Arrays.stream(type.getDeclaredFields())
                .filter(f -> !f.isSynthetic() && !java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                .map(Field::getName)
                .collect(Collectors.toSet());
    }
}
