package net.hwyz.iov.cloud.edd.org.service.application.service;

import net.hwyz.iov.cloud.edd.org.service.domain.exception.BusinessException;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.mapper.DealershipMapper;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * EDD-ORG-DSN-CR-005：门店字段/组合校验、默认值、code 不可修改、唯一性含逻辑删除、
 * 逻辑删除、批量按 code 查询与列表筛选测试。
 */
@ExtendWith(MockitoExtension.class)
class DealershipAppServiceCr005Test {

    @Mock
    private DealershipMapper dealershipMapper;

    private DealershipAppService appService;

    @BeforeEach
    void setUp() {
        appService = new DealershipAppService(dealershipMapper);
    }

    @Test
    @DisplayName("新增：trim、默认 enable=true/sort=0、serviceType 规范化为 S,D,A 顺序")
    void createNormalizesDefaultsAndServiceType() {
        DealershipPo po = validPo();
        po.setCode("  SHDE01  ");
        po.setName(" 上海交付门店 ");
        po.setServiceType(" A, S ");
        po.setShortName("   ");
        po.setEnable(null);
        po.setSort(null);
        po.setLon(" 121.473962 ");
        po.setLat(" 31.234567 ");
        po.setBusinessHours(" 09:00-18:00 , 22:00-02:00 ");
        when(dealershipMapper.countByCodeIncludingInvalid("SHDE01", null)).thenReturn(0);
        when(dealershipMapper.insertPo(any(DealershipPo.class))).thenReturn(1);

        assertThat(appService.createDealership(po)).isEqualTo(1);

        DealershipPo saved = captureInserted();
        assertThat(saved.getId()).isNull();
        assertThat(saved.getCode()).isEqualTo("SHDE01");
        assertThat(saved.getName()).isEqualTo("上海交付门店");
        assertThat(saved.getServiceType()).isEqualTo("S,A");
        assertThat(saved.getShortName()).isNull();
        assertThat(saved.getEnable()).isTrue();
        assertThat(saved.getSort()).isZero();
        assertThat(saved.getLon()).isEqualTo("121.473962");
        assertThat(saved.getLat()).isEqualTo("31.234567");
        assertThat(saved.getBusinessHours()).isEqualTo("09:00-18:00,22:00-02:00");
        assertThat(saved.getRowValid()).isTrue();
        assertThat(saved.getRowVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("必填字段缺失逐项拒绝：code/name/orgCode/regionCode/areaCode/serviceType/state")
    void createRejectsMissingRequiredFields() {
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            DealershipPo po = validPo();
            switch (i) {
                case 0 -> po.setCode(" ");
                case 1 -> po.setName(null);
                case 2 -> po.setOrgCode("");
                case 3 -> po.setRegionCode(null);
                case 4 -> po.setAreaCode(" ");
                case 5 -> po.setServiceType(null);
                default -> po.setState(null);
            }
            String expected = List.of("门店代码", "门店名称", "组织代码", "大区代码", "小区代码", "服务类型", "门店状态").get(i);
            assertThatThrownBy(() -> appService.createDealership(po))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining(expected + "不能为空");
            labels.add(expected);
        }
        verifyNoInteractions(dealershipMapper);
        assertThat(labels).hasSize(7);
    }

    @Test
    @DisplayName("serviceType：仅 S/D/A，空 token 与重复均拒绝，多值按 S,D,A 顺序")
    void serviceTypeValidation() {
        for (String invalid : List.of("X", "S,,D", "S,S", "D,", ",A")) {
            DealershipPo po = validPo();
            po.setServiceType(invalid);
            assertThatThrownBy(() -> appService.normalizeAndValidate(po))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("服务类型");
        }
        DealershipPo po = validPo();
        po.setServiceType("D,S");
        appService.normalizeAndValidate(po);
        assertThat(po.getServiceType()).isEqualTo("S,D");
    }

    @Test
    @DisplayName("storeFormat 可空仅 1/2/3；state 仅 0-5；非法拒绝")
    void enumValidation() {
        DealershipPo po = validPo();
        po.setStoreFormat((short) 4);
        assertThatThrownBy(() -> appService.normalizeAndValidate(po))
                .hasMessageContaining("经营类型");
        po.setStoreFormat((short) 2);
        po.setState("6");
        assertThatThrownBy(() -> appService.normalizeAndValidate(po))
                .hasMessageContaining("门店状态");
        po.setState(" 5 ");
        appService.normalizeAndValidate(po);
        assertThat(po.getState()).isEqualTo("5");
        assertThat(po.getStoreFormat()).isEqualTo((short) 2);
    }

    @Test
    @DisplayName("businessHours：多时段与跨日合法，非法格式/空 token 拒绝")
    void businessHoursValidation() {
        for (String valid : List.of("09:00-18:00", "09:00-18:00,22:00-02:00", "00:00-23:59")) {
            DealershipPo po = validPo();
            po.setBusinessHours(valid);
            appService.normalizeAndValidate(po);
            assertThat(po.getBusinessHours()).isEqualTo(valid);
        }
        for (String invalid : List.of("9:00-18:00", "09:00-24:00", "09:60-18:00", "09:00-18:00,",
                "09:00-18:00,,20:00-22:00", "09:00~18:00", "abc")) {
            DealershipPo po = validPo();
            po.setBusinessHours(invalid);
            assertThatThrownBy(() -> appService.normalizeAndValidate(po))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("营业时间格式");
        }
    }

    @Test
    @DisplayName("经纬度：必须成对、WGS84 范围校验")
    void coordinatesValidation() {
        DealershipPo onlyLon = validPo();
        onlyLon.setLon("121.47");
        assertThatThrownBy(() -> appService.normalizeAndValidate(onlyLon))
                .hasMessageContaining("经度/纬度必须成对填写");
        DealershipPo outLon = validPo();
        outLon.setLon("181");
        outLon.setLat("31");
        assertThatThrownBy(() -> appService.normalizeAndValidate(outLon))
                .hasMessageContaining("经度/纬度必须成对填写");
        DealershipPo outLat = validPo();
        outLat.setLon("121");
        outLat.setLat("-91");
        assertThatThrownBy(() -> appService.normalizeAndValidate(outLat))
                .hasMessageContaining("经度/纬度必须成对填写");
        DealershipPo nonNumber = validPo();
        nonNumber.setLon("abc");
        nonNumber.setLat("31");
        assertThatThrownBy(() -> appService.normalizeAndValidate(nonNumber))
                .hasMessageContaining("经度/纬度必须成对填写");
        DealershipPo ok = validPo();
        ok.setLon("-180");
        ok.setLat("90");
        appService.normalizeAndValidate(ok);
        assertThat(ok.getLon()).isEqualTo("-180");
        assertThat(ok.getLat()).isEqualTo("90");
    }

    @Test
    @DisplayName("email/zipcode/registeredCapital 格式与精度校验")
    void formatsAndCapitalValidation() {
        DealershipPo badEmail = validPo();
        badEmail.setEmail("not-an-email");
        assertThatThrownBy(() -> appService.normalizeAndValidate(badEmail)).hasMessage("电子邮箱格式不正确");

        DealershipPo badZip = validPo();
        badZip.setZipcode("12345");
        assertThatThrownBy(() -> appService.normalizeAndValidate(badZip)).hasMessage("邮政编码应为6位数字");

        DealershipPo negative = validPo();
        negative.setRegisteredCapital(new BigDecimal("-1"));
        assertThatThrownBy(() -> appService.normalizeAndValidate(negative)).hasMessage("注册资金不能小于0");

        DealershipPo scale = validPo();
        scale.setRegisteredCapital(new BigDecimal("1.234"));
        assertThatThrownBy(() -> appService.normalizeAndValidate(scale)).hasMessage("注册资金最多10位整数和2位小数");

        DealershipPo tooLarge = validPo();
        tooLarge.setRegisteredCapital(new BigDecimal("12345678901.00"));
        assertThatThrownBy(() -> appService.normalizeAndValidate(tooLarge)).hasMessage("注册资金最多10位整数和2位小数");

        DealershipPo ok = validPo();
        ok.setRegisteredCapital(new BigDecimal("1234567890.12"));
        ok.setEmail("ok@example.com");
        ok.setZipcode("200000");
        appService.normalizeAndValidate(ok);
        assertThat(ok.getRegisteredCapital()).isEqualByComparingTo("1234567890.12");
        assertThat(ok.getEmail()).isEqualTo("ok@example.com");
        assertThat(ok.getZipcode()).isEqualTo("200000");
    }

    @Test
    @DisplayName("code 唯一包含逻辑删除记录；新增重复拒绝并返回可理解提示")
    void createRejectsDuplicateIncludingInvalid() {
        DealershipPo po = validPo();
        when(dealershipMapper.countByCodeIncludingInvalid("SHDE01", null)).thenReturn(1);
        assertThatThrownBy(() -> appService.createDealership(po))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("门店代码已存在（含已删除门店）");
        verify(dealershipMapper, never()).insertPo(any());
    }

    @Test
    @DisplayName("唯一性校验：修改排除自身，查询参数包含排除ID")
    void checkCodeUniqueExcludesSelf() {
        when(dealershipMapper.countByCodeIncludingInvalid("SHDE01", 9L)).thenReturn(0);
        assertThat(appService.checkCodeUnique(9L, " SHDE01 ")).isTrue();
        verify(dealershipMapper).countByCodeIncludingInvalid("SHDE01", 9L);

        when(dealershipMapper.countByCodeIncludingInvalid("SHDE01", 10L)).thenReturn(1);
        assertThat(appService.checkCodeUnique(10L, "SHDE01")).isFalse();
    }

    @Test
    @DisplayName("DB 唯一键冲突兜底转可理解提示")
    void createConvertsDuplicateKeyException() {
        DealershipPo po = validPo();
        when(dealershipMapper.countByCodeIncludingInvalid("SHDE01", null)).thenReturn(0);
        when(dealershipMapper.insertPo(any())).thenThrow(new DuplicateKeyException("duplicate"));
        assertThatThrownBy(() -> appService.createDealership(po))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("门店代码已存在（含已删除门店）");
    }

    @Test
    @DisplayName("修改：请求 code 与库内不同拒绝并提示「门店代码不可修改」")
    void modifyRejectsCodeChange() {
        DealershipPo existing = existingPo();
        when(dealershipMapper.selectPoById(1L)).thenReturn(existing);
        DealershipPo request = validPo();
        request.setId(1L);
        request.setCode("OTHER01");
        assertThatThrownBy(() -> appService.modifyDealership(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("门店代码不可修改");
        verify(dealershipMapper, never()).updatePo(any());
    }

    @Test
    @DisplayName("修改：仍做唯一校验排除自身；code 相同允许修改并支持清空可选字段")
    void modifyChecksUniqueAndClearsOptionalFields() {
        DealershipPo existing = existingPo();
        when(dealershipMapper.selectPoById(1L)).thenReturn(existing);
        when(dealershipMapper.countByCodeIncludingInvalid("SHDE01", 1L)).thenReturn(1);
        DealershipPo request = validPo();
        request.setId(1L);
        request.setCode("SHDE01");
        assertThatThrownBy(() -> appService.modifyDealership(request))
                .hasMessageContaining("门店代码已存在（含已删除门店）");
        verify(dealershipMapper, never()).updatePo(any());

        when(dealershipMapper.countByCodeIncludingInvalid("SHDE01", 1L)).thenReturn(0);
        when(dealershipMapper.updatePo(any())).thenReturn(1);
        request.setShortName("  ");
        request.setAddress("");
        request.setEmail(null);
        request.setLon(" ");
        request.setLat("");
        request.setEnable(null);
        request.setSort(null);
        assertThat(appService.modifyDealership(request)).isEqualTo(1);
        DealershipPo updated = captureUpdated();
        assertThat(updated.getCode()).isEqualTo("SHDE01");
        assertThat(updated.getShortName()).isNull();
        assertThat(updated.getAddress()).isNull();
        assertThat(updated.getEmail()).isNull();
        assertThat(updated.getLon()).isNull();
        assertThat(updated.getLat()).isNull();
        assertThat(updated.getEnable()).isTrue();
        assertThat(updated.getSort()).isZero();
        assertThat(updated.getCreateBy()).isEqualTo(existing.getCreateBy());
        assertThat(updated.getCreateTime()).isEqualTo(existing.getCreateTime());
    }

    @Test
    @DisplayName("修改：记录不存在或ID缺失拒绝")
    void modifyRejectsMissingRecordOrId() {
        DealershipPo noId = validPo();
        assertThatThrownBy(() -> appService.modifyDealership(noId)).hasMessage("门店ID不能为空");
        DealershipPo request = validPo();
        request.setId(8L);
        when(dealershipMapper.selectPoById(8L)).thenReturn(null);
        assertThatThrownBy(() -> appService.modifyDealership(request)).hasMessage("门店不存在或已删除");
    }

    @Test
    @DisplayName("删除：批量逻辑删除，空入参不访问数据库")
    void deleteUsesBatchLogicalDelete() {
        Long[] ids = {1L, 2L};
        when(dealershipMapper.batchLogicalDeletePo(ids)).thenReturn(2);
        assertThat(appService.deleteDealershipByIds(ids)).isEqualTo(2);
        verify(dealershipMapper).batchLogicalDeletePo(ids);
        verify(dealershipMapper, never()).batchPhysicalDeletePo(any());
        assertThat(appService.deleteDealershipByIds(null)).isZero();
        assertThat(appService.deleteDealershipByIds(new Long[0])).isZero();
    }

    @Test
    @DisplayName("批量按 code 查询：空入参返回 []，去重 trim，过滤失效记录，按 sort ASC/id DESC 排序，超 200 拒绝")
    void getDealershipsByCodes() {
        assertThat(appService.getDealershipsByCodes(null)).isEmpty();
        assertThat(appService.getDealershipsByCodes(List.of())).isEmpty();
        verifyNoInteractions(dealershipMapper);

        List<String> tooMany = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            tooMany.add("C" + i);
        }
        assertThatThrownBy(() -> appService.getDealershipsByCodes(tooMany))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("200");
        verifyNoInteractions(dealershipMapper);

        DealershipPo a = DealershipPo.builder().id(1L).code("A").sort(2).rowValid(true).build();
        DealershipPo b = DealershipPo.builder().id(2L).code("B").sort(2).rowValid(true).build();
        DealershipPo c = DealershipPo.builder().id(3L).code("C").sort(1).rowValid(true).build();
        DealershipPo invalid = DealershipPo.builder().id(4L).code("D").sort(0).rowValid(false).build();
        when(dealershipMapper.selectPoByCodes(List.of("A", "B", "C", "D"))).thenReturn(List.of(a, invalid, b, c));
        List<DealershipPo> result = appService.getDealershipsByCodes(List.of(" A ", "B", "A", "C", "D", "  "));
        assertThat(result).extracting(DealershipPo::getCode).containsExactly("C", "B", "A");
        verify(dealershipMapper).selectPoByCodes(List.of("A", "B", "C", "D"));
    }

    @Test
    @DisplayName("列表筛选：serviceType/state 非法拒绝；合法条件进入查询")
    void searchFilters() {
        assertThatThrownBy(() -> appService.search(null, null, null, null, null, null, null, null,
                "X", null, null, null, null)).hasMessageContaining("服务类型筛选值非法");
        assertThatThrownBy(() -> appService.search(null, null, null, null, null, null, null, null,
                "S", "9", null, null, null)).hasMessageContaining("门店状态筛选值非法");
        verifyNoInteractions(dealershipMapper);

        when(dealershipMapper.selectPoByMap(anyMap())).thenReturn(List.of());
        appService.search("SHDE01", "上海", "R1", "A1", "310000", "310100", "310105", "ORG1",
                "D", "1", Boolean.TRUE, new Date(1L), new Date(2L));
        Map<String, Object> query = captureMap();
        assertThat(query)
                .containsEntry("code", "SHDE01")
                .containsEntry("name", "%上海%")
                .containsEntry("regionCode", "R1")
                .containsEntry("areaCode", "A1")
                .containsEntry("provinceCode", "310000")
                .containsEntry("cityCode", "310100")
                .containsEntry("countyCode", "310105")
                .containsEntry("orgCode", "ORG1")
                .containsEntry("serviceType", "D")
                .containsEntry("state", "1")
                .containsEntry("enable", Boolean.TRUE)
                .containsEntry("beginTime", new Date(1L))
                .containsEntry("endTime", new Date(2L));
    }

    @Test
    @DisplayName("导入批量落库委托 batchInsertPo，空列表返回 0")
    void batchCreateDealerships() {
        assertThat(appService.batchCreateDealerships(List.of())).isZero();
        verifyNoInteractions(dealershipMapper);
        List<DealershipPo> list = List.of(validPo());
        when(dealershipMapper.batchInsertPo(anyList())).thenReturn(1);
        assertThat(appService.batchCreateDealerships(list)).isEqualTo(1);
        verify(dealershipMapper).batchInsertPo(list);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> captureMap() {
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(dealershipMapper).selectPoByMap(captor.capture());
        return captor.getValue();
    }

    private DealershipPo captureInserted() {
        ArgumentCaptor<DealershipPo> captor = ArgumentCaptor.forClass(DealershipPo.class);
        verify(dealershipMapper).insertPo(captor.capture());
        return captor.getValue();
    }

    private DealershipPo captureUpdated() {
        ArgumentCaptor<DealershipPo> captor = ArgumentCaptor.forClass(DealershipPo.class);
        verify(dealershipMapper).updatePo(captor.capture());
        return captor.getValue();
    }

    private DealershipPo existingPo() {
        DealershipPo po = validPo();
        po.setId(1L);
        po.setCode("SHDE01");
        po.setCreateBy("7");
        po.setCreateTime(new Date(1234L));
        po.setRowValid(true);
        return po;
    }

    private DealershipPo validPo() {
        return DealershipPo.builder()
                .code("SHDE01")
                .name("上海交付门店")
                .orgCode("ORG1")
                .regionCode("R1")
                .areaCode("A1")
                .serviceType("S,D")
                .state("1")
                .build();
    }
}
