package net.hwyz.iov.cloud.edd.org.service.adapter.web.controller.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.hwyz.iov.cloud.edd.org.api.enums.DealershipServiceType;
import net.hwyz.iov.cloud.edd.org.api.vo.Dealership;
import net.hwyz.iov.cloud.edd.org.api.vo.DealershipExService;
import net.hwyz.iov.cloud.edd.org.service.application.service.DealershipAppService;
import net.hwyz.iov.cloud.edd.org.service.adapter.web.assembler.DealershipExServiceAssembler;
import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 门店相关服务接口实现类
 *
 * @author hwyz_leo
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/service/dealership")
public class ServiceDealershipController {

    private final DealershipAppService dealershipAppService;

    /**
     * 根据门店代码获取门店信息
     *
     * @param dealershipCode 门店代码
     */
    @GetMapping("/{dealershipCode}")
    public DealershipExService getByCode(@PathVariable String dealershipCode) {
        log.info("根据门店代码[{}]获取门店信息", dealershipCode);
        DealershipPo dealershipPo = dealershipAppService.getDealershipByCode(dealershipCode);
        return DealershipExServiceAssembler.INSTANCE.fromPo(dealershipPo);
    }

    /**
     * 批量按门店代码获取门店基础资料（EDD-ORG-DSN-CR-005）
     * <p>
     * 仅返回 row_valid=1 的记录；缺失的门店代码（不存在或已逻辑删除）不返回。
     *
     * @param codes 门店代码列表
     * @return 门店基础资料列表
     */
    @PostMapping("/batch")
    public List<DealershipExService> getDealershipsByCodes(@RequestBody(required = false) List<String> codes) {
        log.info("批量按门店代码获取门店信息，数量[{}]", codes == null ? 0 : codes.size());
        List<DealershipPo> poList = dealershipAppService.getDealershipsByCodes(codes);
        if (poList == null || poList.isEmpty()) {
            return List.of();
        }
        return poList.stream()
                .map(DealershipExServiceAssembler.INSTANCE::fromPo)
                .collect(java.util.stream.Collectors.toList());
    }

    /**
     * 批量按门店代码获取门店基础资料（方法名别名）
     *
     * @param codes 门店代码列表
     * @return 门店基础资料列表
     */
    public List<DealershipExService> batch(List<String> codes) {
        return getDealershipsByCodes(codes);
    }

    /**
     * 通用门店列表查询（EDD-ORG-DSN-CR-002）
     * <p>
     * 仅做参数接收与委托，筛选、距离计算与排序语义统一保留在 DealershipAppService。
     *
     * @param serviceType  服务类型
     * @param provinceCode 省级行政区代码
     * @param cityCode     地区级行政区代码
     * @param countyCode   县级行政区代码
     * @param requestLon   请求经度
     * @param requestLat   请求纬度
     * @return 门店列表
     */
    @GetMapping("/list")
    public List<Dealership> getDealershipList(@RequestParam DealershipServiceType serviceType,
                                              @RequestParam(required = false) String provinceCode,
                                              @RequestParam(required = false) String cityCode,
                                              @RequestParam(required = false) String countyCode,
                                              @RequestParam(required = false) String requestLon,
                                              @RequestParam(required = false) String requestLat) {
        log.info("服务间调用获取服务类型[{}]门店列表，省[{}]，市[{}]，区[{}]，经度[{}]，纬度[{}]",
                serviceType, provinceCode, cityCode, countyCode, requestLon, requestLat);
        return dealershipAppService.getDealershipList(serviceType, provinceCode, cityCode, countyCode, requestLon, requestLat);
    }

}
