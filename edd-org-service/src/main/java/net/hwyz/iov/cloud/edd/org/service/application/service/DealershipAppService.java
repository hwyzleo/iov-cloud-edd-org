package net.hwyz.iov.cloud.edd.org.service.application.service;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.dict.api.service.DictionaryService;
import net.hwyz.iov.cloud.edd.dict.api.vo.response.DictionaryResponse;
import net.hwyz.iov.cloud.edd.org.api.enums.DealershipServiceType;
import net.hwyz.iov.cloud.edd.org.api.vo.Dealership;
import net.hwyz.iov.cloud.edd.org.api.vo.RegionOption;
import net.hwyz.iov.cloud.edd.org.service.domain.exception.BusinessException;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.converter.DealershipPoConverter;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.mapper.DealershipMapper;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;
import net.hwyz.iov.cloud.framework.common.util.ParamHelper;
import net.hwyz.iov.cloud.framework.web.domain.TreeSelect;
import org.gavaghan.geodesy.Ellipsoid;
import org.gavaghan.geodesy.GeodeticCalculator;
import org.gavaghan.geodesy.GlobalPosition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 销售门店应用服务类
 *
 * @author hwyz_leo
 */
@Slf4j
@Service
public class DealershipAppService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,50}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern ZIPCODE_PATTERN = Pattern.compile("^\\d{6}$");
    private static final Pattern BUSINESS_HOURS_PATTERN =
            Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d-([01]\\d|2[0-3]):[0-5]\\d$");
    private static final List<String> SERVICE_TYPE_ORDER = List.of("S", "D", "A");
    private static final Set<String> VALID_STATES = Set.of("0", "1", "2", "3", "4", "5");
    private static final int MAX_BATCH_CODES = 200;
    private static final int REGION_DEFAULT_LIMIT = 20;
    private static final int REGION_MAX_LIMIT = 50;

    private final DealershipMapper dealershipMapper;
    private final DictionaryService dictionaryService;

    /**
     * 行政区划字典本地缓存 TTL（秒），默认 300 秒
     */
    @Value("${iov.org.region-options.cache-ttl-seconds:300}")
    private long regionCacheTtlSeconds = 300L;

    private final Map<String, RegionDictCache> regionDictCache = new ConcurrentHashMap<>();

    public DealershipAppService(DealershipMapper dealershipMapper) {
        this(dealershipMapper, null);
    }

    @Autowired
    public DealershipAppService(DealershipMapper dealershipMapper, DictionaryService dictionaryService) {
        this.dealershipMapper = dealershipMapper;
        this.dictionaryService = dictionaryService;
    }

    /**
     * 查询门店信息（既有签名兼容）
     *
     * @param code       门店代码
     * @param name       门店名称
     * @param regionCode 大区代码
     * @param areaCode   小区代码
     * @param beginTime  开始时间
     * @param endTime    结束时间
     * @return 门店列表
     */
    public List<DealershipPo> search(String code, String name, String regionCode, String areaCode, Date beginTime,
                                     Date endTime) {
        return search(code, name, regionCode, areaCode, null, null, null, null, null, null, null,
                beginTime, endTime);
    }

    /**
     * 管理后台列表查询（EDD-ORG-DSN-CR-005）
     *
     * @param code         门店代码（精确）
     * @param name         门店名称（模糊）
     * @param regionCode   大区代码
     * @param areaCode     小区代码
     * @param provinceCode 省级行政区代码
     * @param cityCode     地区级行政区代码
     * @param countyCode   县级行政区代码
     * @param orgCode      组织代码
     * @param serviceType  服务类型（S/D/A）
     * @param state        门店状态（0-5）
     * @param enable       是否启用
     * @param beginTime    创建时间起
     * @param endTime      创建时间止
     * @return 门店列表
     */
    public List<DealershipPo> search(String code, String name, String regionCode, String areaCode,
                                     String provinceCode, String cityCode, String countyCode, String orgCode,
                                     String serviceType, String state, Boolean enable, Date beginTime, Date endTime) {
        validateListFilters(serviceType, state);
        Map<String, Object> map = new HashMap<>();
        map.put("code", trimToNull(code));
        map.put("name", ParamHelper.fuzzyQueryParam(name));
        map.put("regionCode", trimToNull(regionCode));
        map.put("areaCode", trimToNull(areaCode));
        map.put("provinceCode", trimToNull(provinceCode));
        map.put("cityCode", trimToNull(cityCode));
        map.put("countyCode", trimToNull(countyCode));
        map.put("orgCode", trimToNull(orgCode));
        map.put("serviceType", trimToNull(serviceType));
        map.put("state", trimToNull(state));
        map.put("enable", enable);
        map.put("beginTime", beginTime);
        map.put("endTime", endTime);
        return dealershipMapper.selectPoByMap(map);
    }

    /**
     * 校验列表筛选条件（服务类型/状态非法时返回可理解错误，不退化为全量查询）
     *
     * @param serviceType 服务类型筛选值
     * @param state       门店状态筛选值
     */
    public void validateListFilters(String serviceType, String state) {
        validateListFilterValues(serviceType, state);
    }

    /**
     * 静态校验列表筛选值（控制器与服务层共用，避免退化为全量查询）
     *
     * @param serviceType 服务类型筛选值
     * @param state       门店状态筛选值
     */
    public static void validateListFilterValues(String serviceType, String state) {
        String service = trimToNullValue(serviceType);
        if (service != null && DealershipServiceType.valOf(service) == null) {
            throw new BusinessException("服务类型筛选值非法，仅支持 S/D/A");
        }
        String st = trimToNullValue(state);
        if (st != null && !VALID_STATES.contains(st)) {
            throw new BusinessException("门店状态筛选值非法，仅支持 0-5");
        }
    }

    private static String trimToNullValue(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 根据关键字门店
     *
     * @param key 关键字
     * @return 用户列表
     */
    public List<TreeSelect> searchByKey(String key) {
        Map<String, Object> map = new HashMap<>();
        map.put("key", ParamHelper.fuzzyQueryParam(key));
        List<DealershipPo> dealershipPoList = dealershipMapper.selectPoByMap(map);
        return dealershipPoList.stream()
                .map(dealershipPo -> {
                    TreeSelect treeSelect = new TreeSelect();
                    treeSelect.setId(dealershipPo.getCode());
                    treeSelect.setLabel(dealershipPo.getName());
                    treeSelect.setType(dealershipPo.getName());
                    return treeSelect;
                })
                .collect(Collectors.toList());
    }

    /**
     * 检查门店代码是否唯一（包含逻辑删除记录）
     *
     * @param dealershipId 门店ID（修改时排除自身）
     * @param code         门店代码
     * @return 结果
     */
    public Boolean checkCodeUnique(Long dealershipId, String code) {
        String trimmed = trimToNull(code);
        if (trimmed == null) {
            return false;
        }
        return dealershipMapper.countByCodeIncludingInvalid(trimmed, dealershipId) == 0;
    }

    /**
     * 根据主键ID获取门店信息
     *
     * @param id 主键ID
     * @return 门店信息
     */
    public DealershipPo getDealershipById(Long id) {
        return dealershipMapper.selectPoById(id);
    }

    /**
     * 根据门店代码获取门店信息
     *
     * @param code 门店代码
     * @return 门店信息
     */
    public DealershipPo getDealershipByCode(String code) {
        return dealershipMapper.selectPoByCode(code);
    }

    /**
     * 获取销售门店列表（Mobile 与内部 list 共用，语义保持不变）
     *
     * @param serviceType  服务类型
     * @param provinceCode 省级行政区代码
     * @param cityCode     地区级行政区代码
     * @param countyCode   县级行政区代码
     * @param requestLon   请求经度
     * @param requestLat   请求纬度
     * @return 销售门店列表
     */
    public List<Dealership> getDealershipList(DealershipServiceType serviceType, String provinceCode, String cityCode,
                                              String countyCode, String requestLon, String requestLat) {
        Map<String, Object> map = new HashMap<>();
        map.put("serviceType", serviceType.name());
        map.put("provinceCode", provinceCode);
        map.put("cityCode", cityCode);
        map.put("countyCode", countyCode);
        map.put("requestLon", requestLon);
        map.put("requestLat", requestLat);
        List<Dealership> dealershipList = new ArrayList<>();
        dealershipMapper.selectPoByMap(map).forEach(dealershipPo -> {
            Dealership dealership = DealershipPoConverter.INSTANCE.toDto(dealershipPo);
            if (StrUtil.isNotBlank(dealershipPo.getLon()) && StrUtil.isNotBlank(dealershipPo.getLat()) &&
                    StrUtil.isNotBlank(requestLon) && StrUtil.isNotBlank(requestLat)) {
                Ellipsoid reference = Ellipsoid.WGS84;
                GeodeticCalculator geoCalc = new GeodeticCalculator();
                GlobalPosition point1 = new GlobalPosition(Double.parseDouble(dealershipPo.getLat()), Double.parseDouble(dealershipPo.getLon()), 0.0);
                GlobalPosition point2 = new GlobalPosition(Double.parseDouble(requestLat), Double.parseDouble(requestLon), 0.0);
                double distance = geoCalc.calculateGeodeticCurve(reference, point2, point1).getEllipsoidalDistance();
                dealership.setDistance(((double) Math.round(distance / 10) / 100));
            }
            dealershipList.add(dealership);
        });
        return dealershipList.stream().sorted(((o1, o2) -> {
            if (o1.getDistance() != null && o2.getDistance() != null) {
                return (int) (o1.getDistance() - o2.getDistance());
            } else {
                return Integer.MAX_VALUE * -1;
            }
        })).toList();
    }

    /**
     * 字段规范化与校验（新增/修改/导入复用同一规则，EDD-ORG-DSN-CR-005）
     *
     * @param po 门店数据对象
     */
    public void normalizeAndValidate(DealershipPo po) {
        if (po == null) {
            throw new BusinessException("门店信息不能为空");
        }
        // 必填与基础格式
        String code = require(po.getCode(), "门店代码", 50);
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new BusinessException("门店代码只能包含字母、数字、下划线和连字符");
        }
        po.setCode(code);
        po.setName(require(po.getName(), "门店名称", 255));

        po.setShortName(optional(po.getShortName(), "简称", 255));
        po.setEngName(optional(po.getEngName(), "英文名称", 255));
        po.setFormerName(optional(po.getFormerName(), "曾用名称", 255));

        Short storeFormat = po.getStoreFormat();
        if (storeFormat != null && storeFormat != 1 && storeFormat != 2 && storeFormat != 3) {
            throw new BusinessException("经营类型仅支持1-直营/2-授权/3-经销");
        }

        po.setServiceType(normalizeServiceType(po.getServiceType()));

        BigDecimal capital = po.getRegisteredCapital();
        if (capital != null) {
            if (capital.compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("注册资金不能小于0");
            }
            if (capital.scale() > 2) {
                throw new BusinessException("注册资金最多10位整数和2位小数");
            }
            int integerDigits = capital.precision() - capital.scale();
            if (integerDigits > 10) {
                throw new BusinessException("注册资金最多10位整数和2位小数");
            }
        }

        po.setShowroomArea(optional(po.getShowroomArea(), "展厅面积", 255));
        po.setGroundArea(optional(po.getGroundArea(), "占地面积", 255));
        po.setBusinessScope(optional(po.getBusinessScope(), "经营范围", 255));
        po.setBusinessHours(normalizeBusinessHours(po.getBusinessHours()));
        po.setAddress(optional(po.getAddress(), "门店地址", 255));

        String lon = optional(po.getLon(), "经度", 50);
        String lat = optional(po.getLat(), "纬度", 50);
        normalizeCoordinates(lon, lat);
        po.setLon(lon);
        po.setLat(lat);

        po.setRegionCode(require(po.getRegionCode(), "大区代码", 50));
        po.setAreaCode(require(po.getAreaCode(), "小区代码", 50));
        po.setOrgCode(require(po.getOrgCode(), "组织代码", 50));
        po.setProvinceCode(optional(po.getProvinceCode(), "省级行政区代码", 20));
        po.setCityCode(optional(po.getCityCode(), "地区级行政区代码", 20));
        po.setCountyCode(optional(po.getCountyCode(), "县级行政区代码", 20));

        po.setFax(optional(po.getFax(), "传真", 50));
        po.setTel(optional(po.getTel(), "电话", 50));
        po.setMobile(optional(po.getMobile(), "手机", 50));
        String zipcode = optional(po.getZipcode(), "邮编", 50);
        if (zipcode != null && !ZIPCODE_PATTERN.matcher(zipcode).matches()) {
            throw new BusinessException("邮政编码应为6位数字");
        }
        po.setZipcode(zipcode);
        String email = optional(po.getEmail(), "电子邮箱", 255);
        if (email != null && !EMAIL_PATTERN.matcher(email).matches()) {
            throw new BusinessException("电子邮箱格式不正确");
        }
        po.setEmail(email);
        po.setServiceTel(optional(po.getServiceTel(), "服务电话", 255));
        po.setLegalPerson(optional(po.getLegalPerson(), "法人", 255));
        po.setManager(optional(po.getManager(), "店长", 255));

        String state = require(po.getState(), "门店状态", 10);
        if (!VALID_STATES.contains(state)) {
            throw new BusinessException("门店状态必须为0-5");
        }
        po.setState(state);

        if (po.getEnable() == null) {
            po.setEnable(Boolean.TRUE);
        }
        if (po.getSort() == null) {
            po.setSort(0);
        }
        po.setDescription(optional(po.getDescription(), "备注", 255));
    }

    /**
     * 新增门店
     *
     * @param dealership 门店信息
     * @return 结果
     */
    public int createDealership(DealershipPo dealership) {
        normalizeAndValidate(dealership);
        if (!checkCodeUnique(null, dealership.getCode())) {
            throw new BusinessException("门店代码已存在（含已删除门店）");
        }
        dealership.setId(null);
        dealership.setRowValid(Boolean.TRUE);
        dealership.setRowVersion(1);
        try {
            return dealershipMapper.insertPo(dealership);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("门店代码已存在（含已删除门店）", e);
        }
    }

    /**
     * 修改门店
     *
     * @param dealership 门店信息
     * @return 结果
     */
    public int modifyDealership(DealershipPo dealership) {
        if (dealership == null || dealership.getId() == null) {
            throw new BusinessException("门店ID不能为空");
        }
        DealershipPo existing = dealershipMapper.selectPoById(dealership.getId());
        if (existing == null) {
            throw new BusinessException("门店不存在或已删除");
        }
        if (StrUtil.isBlank(dealership.getCode())) {
            throw new BusinessException("门店代码不能为空");
        }
        if (!dealership.getCode().trim().equals(existing.getCode())) {
            throw new BusinessException("门店代码不可修改");
        }
        normalizeAndValidate(dealership);
        if (!dealership.getCode().equals(existing.getCode())) {
            throw new BusinessException("门店代码不可修改");
        }
        if (!checkCodeUnique(dealership.getId(), dealership.getCode())) {
            throw new BusinessException("门店代码已存在（含已删除门店）");
        }
        // 保证更新不覆盖 code 与创建审计字段
        dealership.setCode(existing.getCode());
        dealership.setCreateBy(existing.getCreateBy());
        dealership.setCreateTime(existing.getCreateTime());
        dealership.setRowValid(Boolean.TRUE);
        try {
            return dealershipMapper.updatePo(dealership);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("门店代码已存在（含已删除门店）", e);
        }
    }

    /**
     * 批量逻辑删除门店
     *
     * @param ids 门店ID数组
     * @return 结果
     */
    public int deleteDealershipByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return dealershipMapper.batchLogicalDeletePo(ids);
    }

    /**
     * 批量创建门店（导入单事务落库）
     *
     * @param dealershipList 已校验的门店列表
     * @return 插入行数
     */
    @Transactional(rollbackFor = Exception.class)
    public int batchCreateDealerships(List<DealershipPo> dealershipList) {
        if (dealershipList == null || dealershipList.isEmpty()) {
            return 0;
        }
        try {
            return dealershipMapper.batchInsertPo(dealershipList);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("门店代码已存在（含已删除门店）", e);
        }
    }

    /**
     * 按门店代码批量查询有效门店（供内部接口复用）
     *
     * @param codes 门店代码列表
     * @return 有效门店列表，按 sort ASC, id DESC 排序
     */
    public List<DealershipPo> getDealershipsByCodes(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return new ArrayList<>();
        }
        if (codes.size() > MAX_BATCH_CODES) {
            throw new BusinessException("批量查询门店代码数量不能超过200");
        }
        LinkedHashSet<String> distinctCodes = new LinkedHashSet<>();
        for (String code : codes) {
            if (StrUtil.isNotBlank(code)) {
                distinctCodes.add(code.trim());
            }
        }
        if (distinctCodes.isEmpty()) {
            return new ArrayList<>();
        }
        List<DealershipPo> poList = dealershipMapper.selectPoByCodes(new ArrayList<>(distinctCodes));
        if (poList == null) {
            return new ArrayList<>();
        }
        return poList.stream()
                .filter(Objects::nonNull)
                .filter(po -> Boolean.TRUE.equals(po.getRowValid()))
                .sorted(Comparator
                        .comparing(DealershipPo::getSort, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(DealershipPo::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    /**
     * 获取行政区划选项（EDD-DICT 只读，本地缓存，失败降级空列表）
     *
     * @param level      层级 PROVINCE/CITY/COUNTY
     * @param parentCode 父级代码（CITY 为省级代码，COUNTY 为市级代码）
     * @param keyword    关键字（code/name/fullName 模糊）
     * @param limit      返回上限（默认 20，上限 50）
     * @return 行政区划选项
     */
    public List<RegionOption> getRegionOptions(String level, String parentCode, String keyword, Integer limit) {
        String normalizedLevel = trimToNull(level);
        if (!"PROVINCE".equals(normalizedLevel) && !"CITY".equals(normalizedLevel)
                && !"COUNTY".equals(normalizedLevel)) {
            throw new BusinessException("行政区划级别参数非法，仅支持 PROVINCE/CITY/COUNTY");
        }
        String parent = trimToNull(parentCode);
        String kw = trimToNull(keyword);
        int effectiveLimit = normalizeRegionLimit(limit);
        List<RegionOption> options = new ArrayList<>();

        if ("PROVINCE".equals(normalizedLevel)) {
            List<Map<String, Object>> provinceItems = filterEnabled(getDictItems("province"));
            for (Map<String, Object> item : provinceItems) {
                String code = asString(item.get("code"));
                if (StrUtil.isBlank(code)) {
                    continue;
                }
                String name = asString(item.get("name"));
                options.add(RegionOption.builder()
                        .code(code)
                        .name(name)
                        .fullName(name)
                        .level("PROVINCE")
                        .provinceCode(code)
                        .provinceName(name)
                        .build());
            }
        } else if ("CITY".equals(normalizedLevel)) {
            List<Map<String, Object>> cityItems = filterEnabled(getDictItems("city"));
            if (cityItems.isEmpty()) {
                return new ArrayList<>();
            }
            Map<String, String> provinceNames = nameMap(filterEnabled(getDictItems("province")));
            for (Map<String, Object> item : cityItems) {
                String code = asString(item.get("code"));
                if (StrUtil.isBlank(code)) {
                    continue;
                }
                String name = asString(item.get("name"));
                String provinceCode = firstNonBlank(asString(item.get("province_code")),
                        asString(item.get("provinceCode")));
                if (StrUtil.isBlank(provinceCode)) {
                    provinceCode = parent;
                }
                if (parent != null && !parent.equals(provinceCode)) {
                    continue;
                }
                String provinceName = provinceCode == null ? null : provinceNames.get(provinceCode);
                options.add(RegionOption.builder()
                        .code(code)
                        .name(name)
                        .fullName(joinFullName(provinceName, name))
                        .level("CITY")
                        .provinceCode(provinceCode)
                        .provinceName(provinceName)
                        .cityCode(code)
                        .cityName(name)
                        .build());
            }
        } else {
            List<Map<String, Object>> countyItems = filterEnabled(getDictItems("county"));
            if (countyItems.isEmpty()) {
                return new ArrayList<>();
            }
            List<Map<String, Object>> cityItems = filterEnabled(getDictItems("city"));
            Map<String, String> cityNames = nameMap(cityItems);
            Map<String, String> cityProvinceMap = new HashMap<>();
            for (Map<String, Object> city : cityItems) {
                String cityCode = asString(city.get("code"));
                String provinceCode = firstNonBlank(asString(city.get("province_code")),
                        asString(city.get("provinceCode")));
                if (StrUtil.isNotBlank(cityCode) && StrUtil.isNotBlank(provinceCode)) {
                    cityProvinceMap.put(cityCode, provinceCode);
                }
            }
            Map<String, String> provinceNames = nameMap(filterEnabled(getDictItems("province")));
            for (Map<String, Object> item : countyItems) {
                String code = asString(item.get("code"));
                if (StrUtil.isBlank(code)) {
                    continue;
                }
                String name = asString(item.get("name"));
                String cityCode = firstNonBlank(asString(item.get("city_code")),
                        asString(item.get("cityCode")));
                if (StrUtil.isBlank(cityCode)) {
                    cityCode = parent;
                }
                if (parent != null && !parent.equals(cityCode)) {
                    continue;
                }
                String cityName = cityCode == null ? null : cityNames.get(cityCode);
                String provinceCode = cityCode == null ? null : cityProvinceMap.get(cityCode);
                String provinceName = provinceCode == null ? null : provinceNames.get(provinceCode);
                options.add(RegionOption.builder()
                        .code(code)
                        .name(name)
                        .fullName(joinFullName(provinceName, cityName, name))
                        .level("COUNTY")
                        .provinceCode(provinceCode)
                        .cityCode(cityCode)
                        .provinceName(provinceName)
                        .cityName(cityName)
                        .build());
            }
        }

        return options.stream()
                .filter(option -> matchesKeyword(option, kw))
                .sorted(Comparator.comparing(RegionOption::getCode, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(effectiveLimit)
                .collect(Collectors.toList());
    }

    /**
     * 设置行政区划字典缓存 TTL（秒）
     *
     * @param regionCacheTtlSeconds TTL 秒
     */
    public void setRegionCacheTtlSeconds(long regionCacheTtlSeconds) {
        this.regionCacheTtlSeconds = regionCacheTtlSeconds;
    }

    /**
     * 清理行政区划字典缓存
     */
    public void clearRegionCache() {
        regionDictCache.clear();
    }

    private int normalizeRegionLimit(Integer limit) {
        if (limit == null || limit <= 0) {
            return REGION_DEFAULT_LIMIT;
        }
        return Math.min(limit, REGION_MAX_LIMIT);
    }

    private List<Map<String, Object>> getDictItems(String code) {
        if (dictionaryService == null) {
            return new ArrayList<>();
        }
        long ttlMillis = Math.max(0L, regionCacheTtlSeconds) * 1000L;
        long now = System.currentTimeMillis();
        if (ttlMillis > 0) {
            RegionDictCache cached = regionDictCache.get(code);
            if (cached != null && cached.expireAt > now) {
                return cached.items;
            }
        }
        DictionaryResponse response;
        try {
            response = dictionaryService.getDictionary(code);
        } catch (Exception e) {
            log.warn("调用 EDD-DICT 获取字典[{}]失败，降级返回空列表: {}", code, e.getMessage());
            return new ArrayList<>();
        }
        if (response == null) {
            log.warn("调用 EDD-DICT 获取字典[{}]返回空（降级），返回空列表", code);
            return new ArrayList<>();
        }
        List<Map<String, Object>> items = response.getItems();
        if (items == null || items.isEmpty()) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> copy = new ArrayList<>();
        for (Map<String, Object> item : items) {
            if (item != null) {
                copy.add(item);
            }
        }
        if (ttlMillis > 0 && !copy.isEmpty()) {
            regionDictCache.put(code, new RegionDictCache(copy, now + ttlMillis));
        }
        return copy;
    }

    private List<Map<String, Object>> filterEnabled(List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) {
            return new ArrayList<>();
        }
        return items.stream().filter(item -> item != null && isEnabledItem(item.get("enable")))
                .collect(Collectors.toList());
    }

    private boolean isEnabledItem(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof Number n) {
            return n.intValue() != 0;
        }
        String text = value.toString().trim().toLowerCase(Locale.ROOT);
        return !("0".equals(text) || "false".equals(text) || "no".equals(text) || "disabled".equals(text));
    }

    private Map<String, String> nameMap(List<Map<String, Object>> items) {
        Map<String, String> map = new HashMap<>();
        for (Map<String, Object> item : items) {
            String code = asString(item.get("code"));
            if (StrUtil.isNotBlank(code)) {
                map.put(code, asString(item.get("name")));
            }
        }
        return map;
    }

    private String asString(Object value) {
        return value == null ? null : value.toString().trim();
    }

    private String firstNonBlank(String a, String b) {
        return StrUtil.isNotBlank(a) ? a : b;
    }

    private String joinFullName(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (StrUtil.isNotBlank(part)) {
                sb.append(part);
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private boolean matchesKeyword(RegionOption option, String keyword) {
        if (keyword == null) {
            return true;
        }
        String lower = keyword.toLowerCase(Locale.ROOT);
        return containsIgnoreCase(option.getCode(), lower)
                || containsIgnoreCase(option.getName(), lower)
                || containsIgnoreCase(option.getFullName(), lower);
    }

    private boolean containsIgnoreCase(String value, String lowerKeyword) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerKeyword);
    }

    private String normalizeServiceType(String value) {
        String serviceType = require(value, "服务类型", 255);
        String[] tokens = serviceType.split(",", -1);
        Set<String> seen = new LinkedHashSet<>();
        for (String token : tokens) {
            String trimmed = token.trim();
            if (trimmed.isEmpty()) {
                throw new BusinessException("服务类型格式非法，多个服务类型用英文逗号分隔");
            }
            if (DealershipServiceType.valOf(trimmed) == null) {
                throw new BusinessException("服务类型仅支持 S/D/A");
            }
            if (!seen.add(trimmed)) {
                throw new BusinessException("服务类型不能包含重复值");
            }
        }
        if (seen.isEmpty()) {
            throw new BusinessException("服务类型不能为空");
        }
        return SERVICE_TYPE_ORDER.stream().filter(seen::contains).collect(Collectors.joining(","));
    }

    private String normalizeBusinessHours(String value) {
        String businessHours = optional(value, "营业时间", 255);
        if (businessHours == null) {
            return null;
        }
        String[] segments = businessHours.split(",", -1);
        List<String> normalized = new ArrayList<>();
        for (String segment : segments) {
            String trimmed = segment.trim();
            if (trimmed.isEmpty() || !BUSINESS_HOURS_PATTERN.matcher(trimmed).matches()) {
                throw new BusinessException("营业时间格式应为 HH:mm-HH:mm，多时段用逗号分隔（如 09:00-18:00,22:00-02:00）");
            }
            normalized.add(trimmed);
        }
        return String.join(",", normalized);
    }

    private void normalizeCoordinates(String lon, String lat) {
        if (lon == null && lat == null) {
            return;
        }
        if (lon == null || lat == null) {
            throw new BusinessException("经度/纬度必须成对填写且为 WGS84 十进制度");
        }
        BigDecimal lonValue;
        BigDecimal latValue;
        try {
            lonValue = new BigDecimal(lon);
            latValue = new BigDecimal(lat);
        } catch (NumberFormatException e) {
            throw new BusinessException("经度/纬度必须成对填写且为 WGS84 十进制度");
        }
        if (lonValue.compareTo(BigDecimal.valueOf(-180)) < 0 || lonValue.compareTo(BigDecimal.valueOf(180)) > 0
                || latValue.compareTo(BigDecimal.valueOf(-90)) < 0 || latValue.compareTo(BigDecimal.valueOf(90)) > 0) {
            throw new BusinessException("经度/纬度必须成对填写且为 WGS84 十进制度，经度-180~180、纬度-90~90");
        }
    }

    private String require(String value, String label, int maxLength) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new BusinessException(label + "不能为空");
        }
        if (trimmed.length() > maxLength) {
            throw new BusinessException(label + "长度不能超过" + maxLength);
        }
        return trimmed;
    }

    private String optional(String value, String label, int maxLength) {
        String trimmed = trimToNull(value);
        if (trimmed != null && trimmed.length() > maxLength) {
            throw new BusinessException(label + "长度不能超过" + maxLength);
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static final class RegionDictCache {
        private final List<Map<String, Object>> items;
        private final long expireAt;

        private RegionDictCache(List<Map<String, Object>> items, long expireAt) {
            this.items = items;
            this.expireAt = expireAt;
        }
    }

}
