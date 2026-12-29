package net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.mapper;

import net.hwyz.iov.cloud.edd.org.service.infrastructure.persistence.po.DealershipPo;
import net.hwyz.iov.cloud.framework.mysql.dao.BaseDao;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * <p>
 * 销售门店 DAO
 * </p>
 *
 * @author hwyz_leo
 * @since 2024-10-30
 */
@Mapper
public interface DealershipMapper extends BaseDao<DealershipPo, Long> {

    /**
     * 通过code查询门店信息（仅有效记录）
     *
     * @param code 门店编码
     * @return 门店信息
     */
    DealershipPo selectPoByCode(String code);

    /**
     * 统计门店代码占用数（包含逻辑删除记录，用于 code 全局唯一校验）
     *
     * @param code      门店代码
     * @param excludeId 排除的门店ID（修改时排除自身，可为空）
     * @return 占用数
     */
    int countByCodeIncludingInvalid(@Param("code") String code, @Param("excludeId") Long excludeId);

    /**
     * 批量逻辑删除门店（仅对有效记录生效）
     *
     * @param ids 门店ID数组
     * @return 更新行数
     */
    int batchLogicalDeletePo(Long[] ids);

    /**
     * 按门店代码批量查询有效门店（EDD-ORG-DSN-CR-005）
     *
     * @param codes 门店代码集合（已去重）
     * @return 有效门店列表，按 sort ASC, id DESC 排序
     */
    List<DealershipPo> selectPoByCodes(@Param("codes") List<String> codes);

}
