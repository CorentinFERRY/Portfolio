package io.github.corentinferry.home;

/** A stored element of the home content that the admin can put in order. */
interface OrderedElement {

	Long id();

	int position();

	void moveTo(int position);

}
