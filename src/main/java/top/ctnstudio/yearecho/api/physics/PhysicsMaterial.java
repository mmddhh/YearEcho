package top.ctnstudio.yearecho.api.physics;

/**
 * 刚体道具的物理参数。密度按每立方格的质量计算，自旋保留率按每游戏刻计算。
 */
public record PhysicsMaterial(double density, double staticFriction, double dynamicFriction, double restitution,
                              double spinRetention) {
	/** 未单独指定材质时采用的刚体参数。 */
	public static final PhysicsMaterial DEFAULT = new PhysicsMaterial(4.0, 0.58, 0.42, 0.22, 0.92);

	/** 校验密度、摩擦、恢复系数和自旋保留率。 */
	public PhysicsMaterial {
		if (!(density > 0 && Double.isFinite(density) && Double.isFinite(staticFriction)
				&& staticFriction >= dynamicFriction && dynamicFriction >= 0
				&& restitution >= 0 && restitution <= 1 && spinRetention >= 0 && spinRetention <= 1)) {
			throw new IllegalArgumentException("Invalid density, friction, restitution or spin retention");
		}
	}
}
