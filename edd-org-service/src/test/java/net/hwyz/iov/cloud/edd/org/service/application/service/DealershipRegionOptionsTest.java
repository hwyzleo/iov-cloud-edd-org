package net.hwyz.iov.cloud.edd.org.service.application.service;

import net.hwyz.iov.cloud.edd.dict.api.service.DictionaryService;
import net.hwyz.iov.cloud.edd.dict.api.vo.response.DictionaryResponse;
import net.hwyz.iov.cloud.edd.org.api.vo.RegionOption;
import net.hwyz.iov.cloud.edd.org.service.domain.exception.BusinessException;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.mapper.DealershipMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * EDD-ORG-DSN-CR-005 §4.8：行政区划选项映射、父级/关键字/limit 过滤、缓存与降级测试（Mock DictionaryService）。
 */
class DealershipRegionOptionsTest {

    private DictionaryService dictionaryService;
    private DealershipAppService appService;

    @BeforeEach
    void setUp() {
        dictionaryService = mock(DictionaryService.class);
        appService = new DealershipAppService(mock(DealershipMapper.class), dictionaryService);
        appService.setRegionCacheTtlSeconds(300);
        appService.clearRegionCache();
        when(dictionaryService.getDictionary("province")).thenReturn(response("province", "省级行政区", List.of(
                item("code", "440000", "name", "广东省"),
                item("code", "320000", "name", "江苏省"))));
        when(dictionaryService.getDictionary("city")).thenReturn(response("city", "地区级行政区", List.of(
                item("province_code", "440000", "code", "440300", "name", "深圳市"),
                item("province_code", "440000", "code", "440100", "name", "广州市"),
                item("province_code", "320000", "code", "320100", "name", "南京市"))));
        when(dictionaryService.getDictionary("county")).thenReturn(response("county", "县级行政区", List.of(
                item("city_code", "440300", "code", "440305", "name", "南山区"),
                item("city_code", "440300", "code", "440306", "name", "宝安区"),
                item("city_code", "440100", "code", "440103", "name", "荔湾区"))));
    }

    @Test
    @DisplayName("PROVINCE：字段映射与 fullName/provinceCode/provinceName 正确，city 字段为空")
    void provinceMapping() {
        List<RegionOption> options = appService.getRegionOptions("PROVINCE", null, null, null);
        assertThat(options).hasSize(2);
        RegionOption gd = find(options, "440000");
        assertThat(gd.getName()).isEqualTo("广东省");
        assertThat(gd.getFullName()).isEqualTo("广东省");
        assertThat(gd.getLevel()).isEqualTo("PROVINCE");
        assertThat(gd.getProvinceCode()).isEqualTo("440000");
        assertThat(gd.getProvinceName()).isEqualTo("广东省");
        assertThat(gd.getCityCode()).isNull();
        assertThat(gd.getCityName()).isNull();
    }

    @Test
    @DisplayName("CITY：按 parentCode 过滤并就父级省名拼接 fullName")
    void cityFilterAndParentMapping() {
        List<RegionOption> options = appService.getRegionOptions("CITY", "440000", null, null);
        assertThat(options).extracting(RegionOption::getCode).containsExactly("440100", "440300");
        RegionOption sz = find(options, "440300");
        assertThat(sz.getName()).isEqualTo("深圳市");
        assertThat(sz.getFullName()).isEqualTo("广东省深圳市");
        assertThat(sz.getLevel()).isEqualTo("CITY");
        assertThat(sz.getProvinceCode()).isEqualTo("440000");
        assertThat(sz.getProvinceName()).isEqualTo("广东省");
        assertThat(sz.getCityCode()).isEqualTo("440300");
        assertThat(sz.getCityName()).isEqualTo("深圳市");
    }

    @Test
    @DisplayName("COUNTY：按 parentCode 过滤，映射省/市名称与全称")
    void countyFilterAndParentMapping() {
        List<RegionOption> options = appService.getRegionOptions("COUNTY", "440300", null, null);
        assertThat(options).extracting(RegionOption::getCode).containsExactly("440305", "440306");
        RegionOption ns = find(options, "440305");
        assertThat(ns.getName()).isEqualTo("南山区");
        assertThat(ns.getFullName()).isEqualTo("广东省深圳市南山区");
        assertThat(ns.getLevel()).isEqualTo("COUNTY");
        assertThat(ns.getProvinceCode()).isEqualTo("440000");
        assertThat(ns.getProvinceName()).isEqualTo("广东省");
        assertThat(ns.getCityCode()).isEqualTo("440300");
        assertThat(ns.getCityName()).isEqualTo("深圳市");
    }

    @Test
    @DisplayName("keyword 按 code/name/fullName 模糊过滤")
    void keywordFilter() {
        assertThat(appService.getRegionOptions("CITY", null, "深圳", null))
                .extracting(RegionOption::getCode).containsExactly("440300");
        assertThat(appService.getRegionOptions("CITY", null, "3201", null))
                .extracting(RegionOption::getCode).containsExactly("320100");
        assertThat(appService.getRegionOptions("COUNTY", null, "广东省深圳市", null))
                .extracting(RegionOption::getCode).containsExactly("440305", "440306");
        assertThat(appService.getRegionOptions("PROVINCE", null, "不存在", null)).isEmpty();
    }

    @Test
    @DisplayName("limit 默认 20、上限 50、小值生效")
    void limitDefaultsAndCap() {
        List<Map<String, Object>> provinces = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            provinces.add(item("code", String.format("P%03d", i), "name", "省" + i));
        }
        appService.clearRegionCache();
        when(dictionaryService.getDictionary("province")).thenReturn(response("province", "省级行政区", provinces));

        assertThat(appService.getRegionOptions("PROVINCE", null, null, null)).hasSize(20);
        assertThat(appService.getRegionOptions("PROVINCE", null, null, 5)).hasSize(5);
        assertThat(appService.getRegionOptions("PROVINCE", null, null, 100)).hasSize(50);
        assertThat(appService.getRegionOptions("PROVINCE", null, null, 0)).hasSize(20);
    }

    @Test
    @DisplayName("缓存命中：TTL 内重复查询只调用一次字典服务；TTL=0 时每次刷新")
    void cacheHitAndTtl() {
        appService.getRegionOptions("PROVINCE", null, null, null);
        appService.getRegionOptions("PROVINCE", null, "广东", null);
        verify(dictionaryService, times(1)).getDictionary("province");

        appService.setRegionCacheTtlSeconds(0);
        appService.getRegionOptions("PROVINCE", null, null, null);
        appService.getRegionOptions("PROVINCE", null, null, null);
        verify(dictionaryService, times(3)).getDictionary("province");
    }

    @Test
    @DisplayName("降级：fallback null / 异常 / 空 items 返回空列表")
    void fallbackReturnsEmptyList() {
        DictionaryService failing = mock(DictionaryService.class);
        DealershipAppService failingService = new DealershipAppService(mock(DealershipMapper.class), failing);
        when(failing.getDictionary("province")).thenReturn(null);
        when(failing.getDictionary("city")).thenThrow(new RuntimeException("EDD-DICT unavailable"));
        when(failing.getDictionary("county")).thenReturn(response("county", "县级行政区", List.of()));

        assertThat(failingService.getRegionOptions("PROVINCE", null, null, null)).isEmpty();
        assertThat(failingService.getRegionOptions("CITY", null, null, null)).isEmpty();
        assertThat(failingService.getRegionOptions("COUNTY", null, null, null)).isEmpty();
    }

    @Test
    @DisplayName("字典项含 enable 字段时过滤无效项")
    void filtersDisabledItems() {
        Map<String, Object> disabled = item("code", "110000", "name", "禁用省");
        disabled.put("enable", 0);
        Map<String, Object> enabled = item("code", "120000", "name", "启用省");
        enabled.put("enable", 1);
        appService.clearRegionCache();
        when(dictionaryService.getDictionary("province"))
                .thenReturn(response("province", "省级行政区", List.of(disabled, enabled)));
        assertThat(appService.getRegionOptions("PROVINCE", null, null, null))
                .extracting(RegionOption::getCode).containsExactly("120000");
    }

    @Test
    @DisplayName("非法 level 返回可理解错误")
    void invalidLevelRejected() {
        for (String invalid : new String[]{null, "", "TOWN", "province"}) {
            assertThatThrownBy(() -> appService.getRegionOptions(invalid, null, null, null))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("PROVINCE/CITY/COUNTY");
        }
    }

    private RegionOption find(List<RegionOption> options, String code) {
        return options.stream().filter(o -> code.equals(o.getCode())).findFirst()
                .orElseThrow(() -> new AssertionError("缺少区划代码: " + code));
    }

    private DictionaryResponse response(String code, String name, List<Map<String, Object>> items) {
        return DictionaryResponse.builder().code(code).name(name).items(items).build();
    }

    private Map<String, Object> item(String... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(kv[i], kv[i + 1]);
        }
        return map;
    }
}
