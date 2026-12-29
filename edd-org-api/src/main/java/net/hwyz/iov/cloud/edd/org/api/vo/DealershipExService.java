package net.hwyz.iov.cloud.edd.org.api.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 对外服务销售门店
 *
 * @author hwyz_leo
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DealershipExService {

    /**
     * 门店ID
     */
    private Long id;

    /**
     * 门店代码
     */
    private String code;

    /**
     * 门店全称
     */
    private String name;

    /**
     * 简称
     */
    private String shortName;

    /**
     * 英文名称
     */
    private String engName;

    /**
     * 曾用名称
     */
    private String formerName;

    /**
     * 经营类型：1-直营，2-授权，3-经销
     */
    private Short storeFormat;

    /**
     * 服务类型：S-销售，D-交付，A-售后
     */
    private String serviceType;

    /**
     * 注册资金
     */
    private BigDecimal registeredCapital;

    /**
     * 展厅面积
     */
    private String showroomArea;

    /**
     * 占地面积
     */
    private String groundArea;

    /**
     * 经营范围
     */
    private String businessScope;

    /**
     * 营业时间
     */
    private String businessHours;

    /**
     * 门店地址
     */
    private String address;

    /**
     * 地址经度
     */
    private String lon;

    /**
     * 地址纬度
     */
    private String lat;

    /**
     * 大区代码
     */
    private String regionCode;

    /**
     * 小区代码
     */
    private String areaCode;

    /**
     * 组织代码
     */
    private String orgCode;

    /**
     * 省级行政区代码
     */
    private String provinceCode;

    /**
     * 地区级行政区代码
     */
    private String cityCode;

    /**
     * 县级行政区代码
     */
    private String countyCode;

    /**
     * 传真
     */
    private String fax;

    /**
     * 电话
     */
    private String tel;

    /**
     * 手机
     */
    private String mobile;

    /**
     * 邮编
     */
    private String zipcode;

    /**
     * 电子邮箱
     */
    private String email;

    /**
     * 服务电话
     */
    private String serviceTel;

    /**
     * 法人
     */
    private String legalPerson;

    /**
     * 店长
     */
    private String manager;

    /**
     * 门店状态：0-停业，1-营业，2-在建，3-取消，4-整改，5-撤销
     */
    private String state;

    /**
     * 是否启用
     */
    private Boolean enable;

    /**
     * 排序
     */
    private Integer sort;

    /**
     * 备注
     */
    private String description;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 修改时间
     */
    private Date modifyTime;

}
