package cz.vutbr.web.domassign;

import cz.vutbr.web.css.CombinedSelector;
import cz.vutbr.web.css.Declaration;
import cz.vutbr.web.css.StyleSheet;
import cz.vutbr.web.csskit.DeclarationImpl;

/**
 * Adds specificity to declaration from its selector.
 * This class shares declaration with its parent class.
 *
 * @author burgetr
 * @author kapy
 */
public class AssignedDeclaration extends DeclarationImpl implements Declaration {
	
	protected CombinedSelector.Specificity spec;
	protected StyleSheet.Origin origin;
	protected int layerOrder;

	/**
	 * Creates assigned declaration from specificity and shallow copy of declaration
	 * @param d Declaration to be shallow-copied
	 * @param spec Specificity
	 */
	public AssignedDeclaration(Declaration d, CombinedSelector.Specificity spec, StyleSheet.Origin origin) {
		this(d, spec, origin, Integer.MAX_VALUE);
	}

	/**
	 * Creates assigned declaration from specificity, origin, layer order, and shallow copy of declaration
	 * @param d Declaration to be shallow-copied
	 * @param spec Specificity
	 * @param origin Style sheet origin
	 * @param layerOrder Finalized cascade layer order ({@code Integer.MAX_VALUE} for unlayered)
	 */
	public AssignedDeclaration(Declaration d, CombinedSelector.Specificity spec, StyleSheet.Origin origin, int layerOrder) {
		super(d);
		this.spec = spec;
		this.origin = origin;
		this.layerOrder = layerOrder;
	}
	
	/**
	 * Creates assigned declaration from selector and shallow copy of declaration 
	 * @param d Declaration to be shallow-copied
	 * @param s CombinedSelector, which's specificity is computed inside
	 */
	public AssignedDeclaration(Declaration d, CombinedSelector s, StyleSheet.Origin origin) {
		this(d, s.computeSpecificity(), origin, Integer.MAX_VALUE);
	}

	public int getLayerOrder() {
		return layerOrder;
	}
	
	@Override
	public int compareTo(Declaration other) {
		
		if( !(other instanceof AssignedDeclaration))
			return super.compareTo(other);
		
		AssignedDeclaration o = (AssignedDeclaration) other;

		// 1. Origin & importance
		int res = getOriginOrder() - o.getOriginOrder();
		if (res != 0)
			return res;

		// 2. Ensure same importance before layer inversion (Origin.AGENT maps both to 1)
		int impCmp = Boolean.compare(this.important, o.important);
		if (impCmp != 0)
			return impCmp;

		// 3. Inline style (Level.A) beats all stylesheet rules (layered or unlayered)
		//    for both normal and !important declarations per CSS Cascade 5
		int inlineCmp = Integer.compare(
				this.spec.get(CombinedSelector.Specificity.Level.A),
				o.spec.get(CombinedSelector.Specificity.Level.A));
		if (inlineCmp != 0)
			return inlineCmp;

		// 4. Cascade layer order (normal: higher wins; !important: lower wins)
		int layerCmp = this.important
				? Integer.compare(o.layerOrder, this.layerOrder)
				: Integer.compare(this.layerOrder, o.layerOrder);
		if (layerCmp != 0)
			return layerCmp;

		// 5. Selector specificity
		return this.spec.compareTo(o.spec);
	}

	/**
	 * Computes the priority order of the declaration based on its origin and importance
	 * according to the CSS specification.
	 * @return The priority order (1..5).
	 * @see <a href="http://www.w3.org/TR/CSS21/cascade.html#cascading-order">http://www.w3.org/TR/CSS21/cascade.html#cascading-order</a>
	 */
	public int getOriginOrder()
	{
		if (important)
		{
			if (origin == StyleSheet.Origin.AUTHOR)
				return 4;
			else if (origin == StyleSheet.Origin.AGENT)
				return 1;
			else
				return 5;
		}
		else
		{
			if (origin == StyleSheet.Origin.AUTHOR)
				return 3;
			else if (origin == StyleSheet.Origin.AGENT)
				return 1;
			else
				return 2;
		}
	}
	
	/* (non-Javadoc)
	 * @see java.lang.Object#hashCode()
	 */
	@Override
	public int hashCode() {
		final int prime = 31;
		int result = super.hashCode();
		result = prime * result + layerOrder;
		result = prime * result + ((spec == null) ? 0 : spec.hashCode());
		return result;
	}

	/* (non-Javadoc)
	 * @see java.lang.Object#equals(java.lang.Object)
	 */
	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (!super.equals(obj))
			return false;
		if (!(obj instanceof AssignedDeclaration))
			return false;
		AssignedDeclaration other = (AssignedDeclaration) obj;
		if (layerOrder != other.layerOrder)
			return false;
		if (spec == null) {
			if (other.spec != null)
				return false;
		} else if (!spec.equals(other.spec))
			return false;
		return true;
	}
	
	
	
}
