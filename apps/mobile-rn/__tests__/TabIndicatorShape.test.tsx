import React from 'react';
import { StyleSheet } from 'react-native';
import ReactTestRenderer, { act } from 'react-test-renderer';
import { BottomTabBar } from '../src/components/BottomTabBar';
import { getColors } from '../src/theme/tokens';
import { AdminTabBar } from '../src/ui/AdminTabBar';

const colors = getColors('light');

/**
 * Seen on a real phone: Android drops a view that has no background, and the
 * rounded corners are gone when the tab is selected later.
 */
function roundedIconHolders(element: React.ReactElement) {
  let tree!: ReactTestRenderer.ReactTestRenderer;
  act(() => {
    tree = ReactTestRenderer.create(element);
  });
  const holders = tree.root.findAll(node => {
    if (String(node.type) !== 'View') return false;
    const style = StyleSheet.flatten(node.props.style) ?? {};
    return !!style.borderRadius && !!style.height && !!style.width;
  });
  const result = holders.map(node => node.props.collapsable);
  act(() => tree.unmount());
  return result;
}

it('keeps the view behind every tab icon so its corners stay round', () => {
  expect(
    roundedIconHolders(
      <BottomTabBar activeTab="home" colors={colors} onSelect={jest.fn()} />,
    ),
  ).toEqual([false, false, false, false, false]);
});

it('does the same for the admin tabs', () => {
  expect(
    roundedIconHolders(
      <AdminTabBar selected="dashboard" colors={colors} onSelect={jest.fn()} />,
    ),
  ).toEqual([false, false, false, false]);
});
